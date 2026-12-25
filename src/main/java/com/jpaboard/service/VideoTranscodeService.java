package com.jpaboard.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class VideoTranscodeService {

    public static final int SEGMENT_DURATION = 6; // 6-second VOD HLS segments

    private final FileStorageService fileStorageService;
    private final Map<String, Boolean> compatibilityCache = new ConcurrentHashMap<>();
    private final Map<String, Double> durationCache = new ConcurrentHashMap<>();
    private final Map<String, Object> segmentLocks = new ConcurrentHashMap<>();

    public VideoTranscodeService(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    public boolean isBrowserCompatible(Path videoPath) {
        try {
            String cacheKey = videoPath.toAbsolutePath() + "|" + Files.getLastModifiedTime(videoPath).toMillis();
            return compatibilityCache.computeIfAbsent(cacheKey, k -> probeCompatibility(videoPath));
        } catch (IOException e) {
            return true;
        }
    }

    public double getDurationSeconds(Path videoPath) {
        try {
            String cacheKey = videoPath.toAbsolutePath() + "|" + Files.getLastModifiedTime(videoPath).toMillis();
            return durationCache.computeIfAbsent(cacheKey, k -> probeDuration(videoPath));
        } catch (IOException e) {
            return 0.0;
        }
    }

    private boolean probeCompatibility(Path videoPath) {
        String ext = FileStorageService.extractExtension(videoPath.getFileName().toString());
        if (!"mp4".equalsIgnoreCase(ext) && !"webm".equalsIgnoreCase(ext)) {
            return false;
        }

        ProcessBuilder pb = new ProcessBuilder(
                "ffprobe",
                "-v", "error",
                "-select_streams", "v:0",
                "-show_entries", "stream=codec_name,pix_fmt",
                "-of", "csv=p=0",
                videoPath.toAbsolutePath().toString()
        );
        pb.redirectErrorStream(true);

        try {
            Process proc = pb.start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    out.append(line.trim());
                }
            }
            if (!proc.waitFor(8, TimeUnit.SECONDS)) {
                proc.destroyForcibly();
                return true;
            }
            String result = out.toString().toLowerCase();
            boolean compatible = result.contains("h264") && result.contains("yuv420p") && !result.contains("10le") && !result.contains("10be");
            log.info("Codec probe for {} => '{}' (browserCompatible={})", videoPath.getFileName(), result, compatible);
            return compatible;
        } catch (Exception e) {
            log.warn("ffprobe failed for {}: {}", videoPath.getFileName(), e.getMessage());
            return true;
        }
    }

    private double probeDuration(Path videoPath) {
        ProcessBuilder pb = new ProcessBuilder(
                "ffprobe",
                "-v", "error",
                "-show_entries", "format=duration",
                "-of", "csv=p=0",
                videoPath.toAbsolutePath().toString()
        );
        pb.redirectErrorStream(true);

        try {
            Process proc = pb.start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.matches("^[0-9]+(\\.[0-9]+)?$")) {
                        out.setLength(0);
                        out.append(trimmed);
                    }
                }
            }
            if (!proc.waitFor(8, TimeUnit.SECONDS)) {
                proc.destroyForcibly();
                return 0.0;
            }
            return out.length() > 0 ? Double.parseDouble(out.toString()) : 0.0;
        } catch (Exception e) {
            log.warn("Duration probe failed for {}: {}", videoPath.getFileName(), e.getMessage());
            return 0.0;
        }
    }

    /**
     * 전체 러닝타임이 포함된 VOD HLS 플레이리스트(.m3u8)를 생성합니다.
     * - 각 세그먼트 요청마다 세션/UA 바인딩된 서명 스트림 토큰(?st=...)을 강제하여 다운로더 무단 수집을 차단합니다.
     */
    public String generateVodPlaylist(Path videoPath, String encodedStreamToken) {
        double totalDuration = getDurationSeconds(videoPath);
        if (totalDuration <= 0) {
            totalDuration = 3600.0;
        }

        int segmentCount = (int) Math.ceil(totalDuration / SEGMENT_DURATION);
        StringBuilder sb = new StringBuilder();
        sb.append("#EXTM3U\n");
        sb.append("#EXT-X-VERSION:3\n");
        sb.append("#EXT-X-TARGETDURATION:").append(SEGMENT_DURATION).append("\n");
        sb.append("#EXT-X-MEDIA-SEQUENCE:0\n");
        sb.append("#EXT-X-PLAYLIST-TYPE:VOD\n");

        for (int i = 0; i < segmentCount; i++) {
            double start = (double) i * SEGMENT_DURATION;
            double segDur = Math.min(SEGMENT_DURATION, totalDuration - start);
            if (segDur <= 0.05) break;
            sb.append(String.format(Locale.US, "#EXTINF:%.3f,\n", segDur));
            sb.append("seg_").append(i).append(".ts?st=").append(encodedStreamToken).append("\n");
        }
        sb.append("#EXT-X-ENDLIST\n");
        return sb.toString();
    }

    /**
     * Returns a cached 6-second H.264/AAC MPEG-TS segment or generates it on demand in ~0.5s.
     */
    public Path getOrCreateHlsSegment(Path videoPath, int segmentIndex) throws IOException {
        if (segmentIndex < 0) {
            throw new IllegalArgumentException("잘못된 세그먼트 인덱스입니다.");
        }

        String videoKey = hashKey(videoPath.toAbsolutePath() + "|" + Files.getLastModifiedTime(videoPath).toMillis());
        Path cacheDir = Paths.get(System.getProperty("java.io.tmpdir"), "nova-ott-hls-cache", videoKey).toAbsolutePath().normalize();
        Files.createDirectories(cacheDir);

        Path segmentFile = cacheDir.resolve("seg_" + segmentIndex + ".ts").normalize();
        if (Files.exists(segmentFile) && Files.size(segmentFile) > 0) {
            return segmentFile;
        }

        String lockKey = videoKey + "_" + segmentIndex;
        Object lock = segmentLocks.computeIfAbsent(lockKey, k -> new Object());
        synchronized (lock) {
            try {
                if (Files.exists(segmentFile) && Files.size(segmentFile) > 0) {
                    return segmentFile;
                }

                long startSec = (long) segmentIndex * SEGMENT_DURATION;
                Path tempFile = cacheDir.resolve("seg_" + segmentIndex + ".ts.tmp").normalize();

                List<String> cmd = List.of(
                        "ffmpeg",
                        "-hide_banner",
                        "-loglevel", "error",
                        "-ss", String.valueOf(startSec),
                        "-i", videoPath.toAbsolutePath().toString(),
                        "-t", String.valueOf(SEGMENT_DURATION),
                        "-map", "0:v:0",
                        "-map", "0:a:0?",
                        "-c:v", "libx264",
                        "-preset", "ultrafast",
                        "-crf", "23",
                        "-pix_fmt", "yuv420p",
                        "-vf", "scale='min(1280,iw)':-2",
                        "-c:a", "aac",
                        "-b:a", "128k",
                        "-ac", "2",
                        "-output_ts_offset", String.valueOf(startSec),
                        "-f", "mpegts",
                        tempFile.toAbsolutePath().toString(),
                        "-y"
                );

                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.redirectError(ProcessBuilder.Redirect.DISCARD);
                Process process = pb.start();

                boolean finished = process.waitFor(30, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    Files.deleteIfExists(tempFile);
                    throw new IOException("HLS 세그먼트 변환 시간이 초과되었습니다.");
                }
                if (process.exitValue() != 0 || !Files.exists(tempFile) || Files.size(tempFile) == 0) {
                    Files.deleteIfExists(tempFile);
                    throw new IOException("HLS 세그먼트 생성에 실패했습니다.");
                }

                Files.move(tempFile, segmentFile, StandardCopyOption.REPLACE_EXISTING);
                return segmentFile;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("HLS 변환이 중단되었습니다.", e);
            } finally {
                segmentLocks.remove(lockKey);
            }
        }
    }

    public StreamingResponseBody createTranscodeStream(Path videoPath, long startSeconds) {
        return outputStream -> {
            List<String> cmd = new ArrayList<>();
            cmd.add("ffmpeg");
            cmd.add("-hide_banner");
            cmd.add("-loglevel");
            cmd.add("error");
            if (startSeconds > 0) {
                cmd.add("-ss");
                cmd.add(String.valueOf(startSeconds));
            }
            cmd.add("-i");
            cmd.add(videoPath.toAbsolutePath().toString());
            cmd.add("-map");
            cmd.add("0:v:0");
            cmd.add("-map");
            cmd.add("0:a:0?");
            cmd.add("-c:v");
            cmd.add("libx264");
            cmd.add("-preset");
            cmd.add("veryfast");
            cmd.add("-tune");
            cmd.add("zerolatency");
            cmd.add("-crf");
            cmd.add("23");
            cmd.add("-pix_fmt");
            cmd.add("yuv420p");
            cmd.add("-vf");
            cmd.add("scale='min(1280,iw)':-2");
            cmd.add("-c:a");
            cmd.add("aac");
            cmd.add("-b:a");
            cmd.add("128k");
            cmd.add("-ac");
            cmd.add("2");
            cmd.add("-movflags");
            cmd.add("frag_keyframe+empty_moov+default_base_moof");
            cmd.add("-f");
            cmd.add("mp4");
            cmd.add("pipe:1");

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process process = pb.start();
            try (InputStream ffmpegOut = process.getInputStream()) {
                byte[] buffer = new byte[64 * 1024];
                int bytesRead;
                while ((bytesRead = ffmpegOut.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                    outputStream.flush();
                }
            } catch (IOException ignored) {
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
            }
        };
    }

    private String hashKey(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                hex.append(String.format("%02x", digest[i]));
            }
            return hex.toString();
        } catch (Exception e) {
            return String.valueOf(Math.abs(input.hashCode()));
        }
    }
}
