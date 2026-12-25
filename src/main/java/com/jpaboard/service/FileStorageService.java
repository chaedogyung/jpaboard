package com.jpaboard.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private final Path rootLocation;
    private final Map<String, Path> categoryLocations = new HashMap<>();

    public static final Set<String> VIDEO_EXTENSIONS = Set.of("mp4", "webm", "mkv", "mov", "avi");
    public static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "svg");
    public static final Set<String> SUBTITLE_EXTENSIONS = Set.of("vtt");
    public static final Set<String> BOARD_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp", "pdf", "txt", "zip", "docx", "xlsx");

    public FileStorageService(
            @Value("${app.upload.dir:./uploads}") String uploadDir,
            @Value("${app.media.videos:}") String videosDir,
            @Value("${app.media.subtitles:}") String subtitlesDir,
            @Value("${app.media.thumbnails:}") String thumbnailsDir,
            @Value("${app.media.secret-videos:}") String secretVideosDir,
            @Value("${app.media.secret-subtitles:}") String secretSubtitlesDir,
            @Value("${app.media.secret-thumbnails:}") String secretThumbnailsDir,
            @Value("${app.media.board:}") String boardDir
    ) throws IOException {
        this.rootLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(this.rootLocation);

        registerCategory("videos", videosDir);
        registerCategory("subtitles", subtitlesDir);
        registerCategory("thumbnails", thumbnailsDir);
        registerCategory("secret-videos", secretVideosDir);
        registerCategory("secret-subtitles", secretSubtitlesDir);
        registerCategory("secret-thumbnails", secretThumbnailsDir);
        registerCategory("board", boardDir);
    }

    private void registerCategory(String key, String configuredPath) {
        Path p = (configuredPath != null && !configuredPath.isBlank())
                ? Paths.get(configuredPath).toAbsolutePath().normalize()
                : this.rootLocation.resolve(key).normalize();
        this.categoryLocations.put(key, p);
    }

    public String storeFile(MultipartFile file, String subDir, Set<String> allowedExtensions, long maxBytes) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException("파일 크기가 허용된 최대 용량을 초과했습니다.");
        }

        String originalName = StringUtils.cleanPath(file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
        String ext = extractExtension(originalName);
        if (ext.isEmpty() || !allowedExtensions.contains(ext)) {
            throw new IllegalArgumentException("허용되지 않은 파일 형식입니다: ." + ext);
        }

        Path targetDir = resolveSubDir(subDir);
        Files.createDirectories(targetDir);

        String storedName = UUID.randomUUID() + "." + ext;
        Path destination = targetDir.resolve(storedName).normalize();
        if (!destination.startsWith(targetDir)) {
            throw new SecurityException("잘못된 파일 저장 경로입니다.");
        }

        Files.copy(file.getInputStream(), destination, StandardCopyOption.REPLACE_EXISTING);
        return storedName;
    }

    public Path loadSafePath(String subDir, String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("파일명이 비어 있습니다.");
        }
        String cleanName = extractBaseFilename(filename);
        if (cleanName.isBlank() || cleanName.contains("..") || cleanName.contains("/") || cleanName.contains("\\")) {
            throw new SecurityException("허용되지 않은 파일명입니다.");
        }
        Path targetDir = resolveSubDir(subDir);
        Path file = targetDir.resolve(cleanName).normalize();
        if (!file.startsWith(targetDir)) {
            throw new SecurityException("허용되지 않은 파일 경로 접근입니다.");
        }
        return file;
    }

    public Path resolveSubDir(String subDir) {
        Path mapped = this.categoryLocations.get(subDir);
        if (mapped != null) {
            return mapped;
        }
        Path dir = this.rootLocation.resolve(subDir).normalize();
        if (!dir.startsWith(this.rootLocation)) {
            throw new SecurityException("잘못된 디렉토리 경로입니다.");
        }
        return dir;
    }

    public void deleteQuietly(String subDir, String filename) {
        if (filename == null || filename.isBlank()) return;
        try {
            Path path = loadSafePath(subDir, filename);
            Files.deleteIfExists(path);
        } catch (Exception ignored) {
        }
    }

    public static String extractBaseFilename(String pathOrName) {
        if (pathOrName == null) return "";
        int lastBackslash = pathOrName.lastIndexOf('\\');
        int lastSlash = pathOrName.lastIndexOf('/');
        int idx = Math.max(lastBackslash, lastSlash);
        return idx >= 0 ? pathOrName.substring(idx + 1) : pathOrName;
    }

    public static String extractExtension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        if (dot <= 0 || dot == filename.length() - 1) return "";
        return filename.substring(dot + 1).toLowerCase();
    }
}
