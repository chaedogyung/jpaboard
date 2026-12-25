package com.jpaboard.controller;

import com.jpaboard.config.StreamTokenService;
import com.jpaboard.service.FileStorageService;
import com.jpaboard.service.VideoTranscodeService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 보안 미디어 스트리밍 컨트롤러
 * - 모든 영상/HLS 요청에 세션+User-Agent 바인딩된 단기 서명 토큰(?st=...) 검증을 강제합니다.
 * - 크롬 확장 프로그램·외부 다운로더(navigate/핫링크/병렬 폭주/다운로더 UA)를 403/429로 차단합니다.
 * - URL에 원본 영상 파일명을 노출하지 않으며, 브라우저 디스크 캐싱(no-store)을 금지합니다.
 */
@RestController
@RequestMapping("/media")
@RequiredArgsConstructor
public class MediaController {

    private final FileStorageService fileStorageService;
    private final VideoTranscodeService videoTranscodeService;
    private final StreamTokenService streamTokenService;
    private static final long CHUNK_SIZE = 2 * 1024 * 1024;

    // --- 일반 동영상 서명 토큰 기반 스트리밍 (원본 파일명 비노출) ---
    @GetMapping("/video/stream")
    public ResponseEntity<StreamingResponseBody> streamVideo(
            @RequestParam("st") String streamToken,
            @RequestHeader HttpHeaders headers,
            HttpServletRequest request) throws IOException {
        return guardedVideoStream("videos", streamToken, headers, request);
    }

    @GetMapping("/hls/playlist")
    public ResponseEntity<String> getHlsPlaylist(
            @RequestParam("st") String streamToken,
            HttpServletRequest request) {
        return guardedHlsPlaylist("videos", streamToken, request);
    }

    @GetMapping("/hls/seg_{index}.ts")
    public ResponseEntity<Resource> getHlsSegment(
            @PathVariable int index,
            @RequestParam("st") String streamToken,
            HttpServletRequest request) throws IOException {
        return guardedHlsSegment("videos", index, streamToken, request);
    }

    // --- 시크릿 전용 동영상 서명 토큰 기반 스트리밍 (ROLE_SECRET + 토큰 이중 검증) ---
    @GetMapping("/secret/video/stream")
    public ResponseEntity<StreamingResponseBody> streamSecretVideo(
            @RequestParam("st") String streamToken,
            @RequestHeader HttpHeaders headers,
            HttpServletRequest request) throws IOException {
        return guardedVideoStream("secret-videos", streamToken, headers, request);
    }

    @GetMapping("/secret/hls/playlist")
    public ResponseEntity<String> getSecretHlsPlaylist(
            @RequestParam("st") String streamToken,
            HttpServletRequest request) {
        return guardedHlsPlaylist("secret-videos", streamToken, request);
    }

    @GetMapping("/secret/hls/seg_{index}.ts")
    public ResponseEntity<Resource> getSecretHlsSegment(
            @PathVariable int index,
            @RequestParam("st") String streamToken,
            HttpServletRequest request) throws IOException {
        return guardedHlsSegment("secret-videos", index, streamToken, request);
    }

    // --- 썸네일 & 자막 ---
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

    private ResponseEntity<String> guardedHlsPlaylist(String subDir, String streamToken, HttpServletRequest request) {
        if (streamTokenService.isSuspiciousDownloaderRequest(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        if (!streamTokenService.allowRequest(request)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body("Too Many Requests");
        }
        String filename;
        try {
            filename = streamTokenService.validateAndExtractFilename(streamToken, subDir, request);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }

        Path path = fileStorageService.loadSafePath(subDir, filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }
        String encodedToken = URLEncoder.encode(streamToken, StandardCharsets.UTF_8);
        String playlist = videoTranscodeService.generateVodPlaylist(path, encodedToken);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.apple.mpegurl"))
                .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, private")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(playlist);
    }

    private ResponseEntity<Resource> guardedHlsSegment(String subDir, int index, String streamToken, HttpServletRequest request) throws IOException {
        if (streamTokenService.isSuspiciousDownloaderRequest(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (!streamTokenService.allowRequest(request)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        String filename;
        try {
            filename = streamTokenService.validateAndExtractFilename(streamToken, subDir, request);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Path path = fileStorageService.loadSafePath(subDir, filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }
        Path segment = videoTranscodeService.getOrCreateHlsSegment(path, index);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("video/MP2T"))
                .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, private")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(new FileSystemResource(segment));
    }

    private ResponseEntity<StreamingResponseBody> guardedVideoStream(
            String subDir, String streamToken, HttpHeaders headers, HttpServletRequest request) throws IOException {
        if (streamTokenService.isSuspiciousDownloaderRequest(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (!streamTokenService.allowRequest(request)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        String filename;
        try {
            filename = streamTokenService.validateAndExtractFilename(streamToken, subDir, request);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Path path = fileStorageService.loadSafePath(subDir, filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }

        if (!videoTranscodeService.isBrowserCompatible(path)) {
            StreamingResponseBody stream = videoTranscodeService.createTranscodeStream(path, 0L);
            return ResponseEntity.ok()
                    .contentType(MediaType.valueOf("video/mp4"))
                    .header(HttpHeaders.ACCEPT_RANGES, "none")
                    .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, private")
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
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
                .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, private")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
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

        try {
            String cleanName = FileStorageService.extractBaseFilename(filename);
            if (!cleanName.isBlank() && !cleanName.contains("..")) {
                Path localThumb = Paths.get("./uploads", subDir, cleanName).toAbsolutePath().normalize();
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
                .body(new ByteArrayResource(svg.getBytes(StandardCharsets.UTF_8)));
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
