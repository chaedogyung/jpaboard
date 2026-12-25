package com.jpaboard.controller;

import com.jpaboard.service.FileStorageService;
import com.jpaboard.service.VideoTranscodeService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 보안 미디어 스트리밍 컨트롤러
 * - 지정된 미디어 폴더 외 경로 탐색(Path Traversal)을 차단하며,
 * - 브라우저 호환 H.264 영상은 HTTP 206 Range 스트리밍, 비호환 영상(HEVC/MKV/AVI)은 VOD HLS로 자동 스트리밍합니다.
 */
@RestController
@RequestMapping("/media")
@RequiredArgsConstructor
public class MediaController {

    private final FileStorageService fileStorageService;
    private final VideoTranscodeService videoTranscodeService;
    private static final long CHUNK_SIZE = 2 * 1024 * 1024;

    // --- Direct / Fallback MP4 Streaming ---
    @GetMapping("/video/{filename}")
    public ResponseEntity<StreamingResponseBody> streamVideo(@PathVariable String filename,
                                                             @RequestParam(value = "t", required = false, defaultValue = "0") long startSeconds,
                                                             @RequestHeader HttpHeaders headers) throws IOException {
        return streamVideoFromDir("videos", filename, startSeconds, headers);
    }

    @GetMapping("/secret/video/{filename}")
    public ResponseEntity<StreamingResponseBody> streamSecretVideo(@PathVariable String filename,
                                                                   @RequestParam(value = "t", required = false, defaultValue = "0") long startSeconds,
                                                                   @RequestHeader HttpHeaders headers) throws IOException {
        return streamVideoFromDir("secret-videos", filename, startSeconds, headers);
    }

    // --- VOD HLS Streaming (Full Duration + Instant Seeking for HEVC/x265/MKV) ---
    @GetMapping("/hls/video/{filename}/index.m3u8")
    public ResponseEntity<String> getHlsPlaylist(@PathVariable String filename) {
        return serveHlsPlaylist("videos", filename);
    }

    @GetMapping("/hls/video/{filename}/seg_{index}.ts")
    public ResponseEntity<Resource> getHlsSegment(@PathVariable String filename, @PathVariable int index) throws IOException {
        return serveHlsSegment("videos", filename, index);
    }

    @GetMapping("/secret/hls/video/{filename}/index.m3u8")
    public ResponseEntity<String> getSecretHlsPlaylist(@PathVariable String filename) {
        return serveHlsPlaylist("secret-videos", filename);
    }

    @GetMapping("/secret/hls/video/{filename}/seg_{index}.ts")
    public ResponseEntity<Resource> getSecretHlsSegment(@PathVariable String filename, @PathVariable int index) throws IOException {
        return serveHlsSegment("secret-videos", filename, index);
    }

    // --- Thumbnails & Subtitles ---
    @GetMapping("/thumbnail/{filename}")
    public ResponseEntity<Resource> getThumbnail(@PathVariable String filename) throws IOException {
        return serveThumbnailOrFallback("thumbnails", filename, false);
    }

    @GetMapping("/secret/thumbnail/{filename}")
    public ResponseEntity<Resource> getSecretThumbnail(@PathVariable String filename) throws IOException {
        return serveThumbnailOrFallback("secret-thumbnails", filename, true);
    }

    @GetMapping("/subtitle/{filename}")
    public ResponseEntity<Resource> getSubtitle(@PathVariable String filename) throws IOException {
        return serveStaticFile("subtitles", filename, MediaType.parseMediaType("text/vtt;charset=UTF-8"));
    }

    @GetMapping("/secret/subtitle/{filename}")
    public ResponseEntity<Resource> getSecretSubtitle(@PathVariable String filename) throws IOException {
        return serveStaticFile("secret-subtitles", filename, MediaType.parseMediaType("text/vtt;charset=UTF-8"));
    }

    private ResponseEntity<String> serveHlsPlaylist(String subDir, String filename) {
        Path path = fileStorageService.loadSafePath(subDir, filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }
        String playlist = videoTranscodeService.generateVodPlaylist(path);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.apple.mpegurl"))
                .cacheControl(CacheControl.noCache())
                .body(playlist);
    }

    private ResponseEntity<Resource> serveHlsSegment(String subDir, String filename, int index) throws IOException {
        Path path = fileStorageService.loadSafePath(subDir, filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }
        Path segment = videoTranscodeService.getOrCreateHlsSegment(path, index);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("video/MP2T"))
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)))
                .body(new FileSystemResource(segment));
    }

    private ResponseEntity<StreamingResponseBody> streamVideoFromDir(String subDir, String filename, long startSeconds, HttpHeaders headers) throws IOException {
        Path path = fileStorageService.loadSafePath(subDir, filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }

        if (!videoTranscodeService.isBrowserCompatible(path)) {
            StreamingResponseBody stream = videoTranscodeService.createTranscodeStream(path, Math.max(0L, startSeconds));
            return ResponseEntity.ok()
                    .contentType(MediaType.valueOf("video/mp4"))
                    .header(HttpHeaders.ACCEPT_RANGES, "none")
                    .header("X-Video-Transcoded", "true")
                    .cacheControl(CacheControl.noStore())
                    .body(stream);
        }

        long fileLength = Files.size(path);
        long rangeStart = 0;
        long rangeEnd = Math.min(CHUNK_SIZE - 1, fileLength - 1);

        if (headers.getRange() != null && !headers.getRange().isEmpty()) {
            HttpRange range = headers.getRange().get(0);
            rangeStart = range.getRangeStart(fileLength);
            long requestedEnd = range.getRangeEnd(fileLength);
            rangeEnd = Math.min(requestedEnd, rangeStart + CHUNK_SIZE - 1);
        }

        long contentLength = rangeEnd - rangeStart + 1;
        final long start = rangeStart;
        final long length = contentLength;

        StreamingResponseBody body = outputStream -> {
            try (RandomAccessFile raf = new RandomAccessFile(path.toFile(), "r")) {
                raf.seek(start);
                byte[] buffer = new byte[64 * 1024];
                long remaining = length;
                while (remaining > 0) {
                    int read = raf.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (read == -1) break;
                    outputStream.write(buffer, 0, read);
                    remaining -= read;
                }
            } catch (IOException ignored) {
            }
        };

        String probe = Files.probeContentType(path);
        MediaType mediaType = probe != null ? MediaType.parseMediaType(probe) : MediaType.valueOf("video/mp4");

        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .contentType(mediaType)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(contentLength))
                .header(HttpHeaders.CONTENT_RANGE, "bytes " + rangeStart + "-" + rangeEnd + "/" + fileLength)
                .body(body);
    }

    private ResponseEntity<Resource> serveThumbnailOrFallback(String subDir, String filename, boolean isSecret) throws IOException {
        try {
            Path path = fileStorageService.loadSafePath(subDir, filename);
            if (Files.exists(path) && Files.isRegularFile(path) && Files.isReadable(path)) {
                Resource resource = new FileSystemResource(path);
                String probe = Files.probeContentType(path);
                MediaType mediaType = probe != null ? MediaType.parseMediaType(probe) : MediaType.IMAGE_PNG;
                return ResponseEntity.ok()
                        .contentType(mediaType)
                        .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)))
                        .body(resource);
            }
        } catch (Exception ignored) {
        }

        // Also check local ./uploads/thumbnails fallback (when E:\images is NTFS-restricted)
        try {
            String cleanName = FileStorageService.extractBaseFilename(filename);
            if (!cleanName.isBlank() && !cleanName.contains("..")) {
                Path localThumb = java.nio.file.Paths.get("./uploads", subDir, cleanName).toAbsolutePath().normalize();
                if (Files.exists(localThumb) && Files.isRegularFile(localThumb) && Files.isReadable(localThumb)) {
                    Resource resource = new FileSystemResource(localThumb);
                    String probe = Files.probeContentType(localThumb);
                    MediaType mediaType = probe != null ? MediaType.parseMediaType(probe) : MediaType.IMAGE_JPEG;
                    return ResponseEntity.ok()
                            .contentType(mediaType)
                            .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)))
                            .body(resource);
                }
            }
        } catch (Exception ignored) {
        }

        // Sleek dark cinematic SVG fallback so broken alt text never leaks on screen
        String c1 = isSecret ? "#1f1408" : "#0f172a";
        String c2 = isSecret ? "#b45309" : "#991b1b";
        String label = isSecret ? "NOVA SECRET" : "NOVA OTT";
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 450" width="800" height="450">
                  <defs>
                    <linearGradient id="bg" x1="0%%" y1="0%%" x2="100%%" y2="100%%">
                      <stop offset="0%%" stop-color="%s"/>
                      <stop offset="100%%" stop-color="%s"/>
                    </linearGradient>
                  </defs>
                  <rect width="800" height="450" fill="url(#bg)"/>
                  <circle cx="650" cy="120" r="170" fill="#ffffff" fill-opacity="0.06"/>
                  <circle cx="150" cy="360" r="200" fill="#000000" fill-opacity="0.25"/>
                  <text x="400" y="235" text-anchor="middle" fill="#ffffff" fill-opacity="0.22" font-family="sans-serif" font-size="38" font-weight="900" letter-spacing="4">%s</text>
                </svg>
                """.formatted(c1, c2, label);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/svg+xml;charset=UTF-8"))
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofMinutes(10)))
                .body(new org.springframework.core.io.ByteArrayResource(svg.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private ResponseEntity<Resource> serveStaticFile(String subDir, String filename, MediaType defaultType) throws IOException {
        Path path = fileStorageService.loadSafePath(subDir, filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = new FileSystemResource(path);
        String probe = Files.probeContentType(path);
        MediaType mediaType = probe != null ? MediaType.parseMediaType(probe) : defaultType;
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)))
                .body(resource);
    }
}
