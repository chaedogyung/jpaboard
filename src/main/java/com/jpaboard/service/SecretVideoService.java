package com.jpaboard.service;

import com.jpaboard.entity.Secret_videos;
import com.jpaboard.repository.SecretVideoRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Date;
import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class SecretVideoService {

    private final SecretVideoRepository secretVideoRepository;
    private final FileStorageService fileStorageService;

    private static final long MAX_VIDEO_SIZE = 500L * 1024 * 1024;
    private static final long MAX_OTHER_FILE_SIZE = 20L * 1024 * 1024;

    public Secret_videos saveVideo(MultipartFile videoFile, MultipartFile subtitle, MultipartFile thumbnailFile,
                                   String title, String description, String genre, Date releaseDate,
                                   Integer duration, String language, String ageRating) throws IOException {

        String videoFileName = fileStorageService.storeFile(
                videoFile, "secret-videos", FileStorageService.VIDEO_EXTENSIONS, MAX_VIDEO_SIZE);
        String subFileName = fileStorageService.storeFile(
                subtitle, "secret-subtitles", FileStorageService.SUBTITLE_EXTENSIONS, MAX_OTHER_FILE_SIZE);
        String thumbFileName = fileStorageService.storeFile(
                thumbnailFile, "secret-thumbnails", FileStorageService.IMAGE_EXTENSIONS, MAX_OTHER_FILE_SIZE);

        Secret_videos secretVideo = new Secret_videos();
        secretVideo.setTitle(title);
        secretVideo.setDescription(description);
        secretVideo.setGenre(genre);
        secretVideo.setRelease_date(releaseDate);
        secretVideo.setDuration(duration);
        secretVideo.setLanguage(language);
        secretVideo.setAge_rating(ageRating);
        secretVideo.setVideo_url(videoFileName);
        secretVideo.setSubtitle_file_path(subFileName);
        secretVideo.setThumbnail_url(thumbFileName);

        return secretVideoRepository.save(secretVideo);
    }

    public List<Secret_videos> getAllVideos() {
        List<Secret_videos> list = secretVideoRepository.findAll();
        list.sort(java.util.Comparator.comparingLong((Secret_videos v) -> v.getVideo_id() == null ? 0L : v.getVideo_id()).reversed());
        return list;
    }

    public Secret_videos getVideoById(Long videoId) {
        return secretVideoRepository.findById(videoId)
                .orElseThrow(() -> new IllegalArgumentException("시크릿 동영상을 찾을 수 없습니다. ID: " + videoId));
    }

    public void deleteVideo(Long videoId) {
        Secret_videos video = getVideoById(videoId);
        fileStorageService.deleteQuietly("secret-videos", video.getVideo_url());
        fileStorageService.deleteQuietly("secret-subtitles", video.getSubtitle_file_path());
        fileStorageService.deleteQuietly("secret-thumbnails", video.getThumbnail_url());
        secretVideoRepository.delete(video);
    }
}
