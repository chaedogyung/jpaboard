package com.jpaboard.service;

import com.jpaboard.dto.VideoDetailDto;
import com.jpaboard.entity.*;
import com.jpaboard.repository.*;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional
@RequiredArgsConstructor
public class VideoService {

    private final VideoRepository videoRepository;
    private final LikeRepository likeRepository;
    private final MemberRepository memberRepository;
    private final GenresRepository genresRepository;
    private final WatchlistRepository watchlistRepository;
    private final ViewingHistoryRepository viewingHistoryRepository;
    private final VideoReviewRepository videoReviewRepository;
    private final FileStorageService fileStorageService;

    private static final long MAX_VIDEO_SIZE = 500L * 1024 * 1024;
    private static final long MAX_OTHER_FILE_SIZE = 20L * 1024 * 1024;

    public Videos saveVideo(MultipartFile videoFile, MultipartFile subtitle, MultipartFile thumbnailFile,
                            String title, String description, String genre, Date releaseDate, Integer duration,
                            String language, String ageRating, String contentType, String director,
                            String castMembers, String videoQuality, boolean featured) throws IOException {

        String videoFileName = fileStorageService.storeFile(
                videoFile, "videos", FileStorageService.VIDEO_EXTENSIONS, MAX_VIDEO_SIZE);
        String subFileName = fileStorageService.storeFile(
                subtitle, "subtitles", FileStorageService.SUBTITLE_EXTENSIONS, MAX_OTHER_FILE_SIZE);
        String thumbFileName = fileStorageService.storeFile(
                thumbnailFile, "thumbnails", FileStorageService.IMAGE_EXTENSIONS, MAX_OTHER_FILE_SIZE);

        Videos video = new Videos();
        video.setTitle(title);
        video.setDescription(description);
        video.setGenre(genre);
        video.setRelease_date(releaseDate);
        video.setDuration(duration);
        video.setLanguage(language);
        video.setAge_rating(ageRating);
        video.setContentType(contentType != null && !contentType.isBlank() ? contentType : "MOVIE");
        video.setDirector(director);
        video.setCastMembers(castMembers);
        video.setVideoQuality(videoQuality != null && !videoQuality.isBlank() ? videoQuality : "FHD 1080p");
        video.setFeatured(featured);
        video.setVideo_url(videoFileName);
        video.setSubtitle_file_path(subFileName);
        video.setThumbnail_url(thumbFileName);

        return videoRepository.save(video);
    }

    public Videos updateVideo(Long videoId, String title, String description, String genre, Date releaseDate,
                              Integer duration, String language, String ageRating, String contentType,
                              String director, String castMembers, String videoQuality, boolean featured,
                              MultipartFile thumbnailFile, MultipartFile subtitle) throws IOException {
        Videos video = videoRepository.findById(videoId)
                .orElseThrow(() -> new IllegalArgumentException("동영상을 찾을 수 없습니다. ID: " + videoId));

        video.setTitle(title);
        video.setDescription(description);
        video.setGenre(genre);
        if (releaseDate != null) video.setRelease_date(releaseDate);
        if (duration != null) video.setDuration(duration);
        video.setLanguage(language);
        video.setAge_rating(ageRating);
        if (contentType != null && !contentType.isBlank()) video.setContentType(contentType);
        video.setDirector(director);
        video.setCastMembers(castMembers);
        if (videoQuality != null && !videoQuality.isBlank()) video.setVideoQuality(videoQuality);
        video.setFeatured(featured);

        if (thumbnailFile != null && !thumbnailFile.isEmpty()) {
            String newThumb = fileStorageService.storeFile(
                    thumbnailFile, "thumbnails", FileStorageService.IMAGE_EXTENSIONS, MAX_OTHER_FILE_SIZE);
            video.setThumbnail_url(newThumb);
        }
        if (subtitle != null && !subtitle.isEmpty()) {
            String newSub = fileStorageService.storeFile(
                    subtitle, "subtitles", FileStorageService.SUBTITLE_EXTENSIONS, MAX_OTHER_FILE_SIZE);
            video.setSubtitle_file_path(newSub);
        }

        return videoRepository.save(video);
    }

    public void deleteVideo(Long videoId) {
        Videos video = videoRepository.findById(videoId)
                .orElseThrow(() -> new IllegalArgumentException("동영상을 찾을 수 없습니다. ID: " + videoId));
        likeRepository.deleteAllByVideoId(videoId);
        watchlistRepository.deleteByVideo_VideoId(videoId);
        viewingHistoryRepository.deleteAllByVideoId(videoId);
        videoReviewRepository.deleteByVideo_VideoId(videoId);
        videoRepository.delete(video);
    }

    public List<Videos> getAllVideos() {
        return videoRepository.findAllByOrderByVideoIdDesc();
    }

    public Videos getVideoEntity(Long videoId) {
        return videoRepository.findById(videoId)
                .orElseThrow(() -> new IllegalArgumentException("동영상을 찾을 수 없습니다. ID: " + videoId));
    }

    public List<Videos> getFeaturedVideos() {
        List<Videos> featured = videoRepository.findByFeaturedTrueOrderByVideoIdDesc();
        if (featured.isEmpty()) {
            return videoRepository.findTop10ByOrderByViewCountDesc();
        }
        return featured;
    }

    public List<Videos> getTrendingVideos() {
        return videoRepository.findTop10ByOrderByViewCountDesc();
    }

    public List<Videos> getVideosFiltered(String genre, String contentType, String sort) {
        List<Videos> videos;
        if (genre != null && !genre.isBlank() && !"ALL".equalsIgnoreCase(genre)) {
            videos = videoRepository.findByGenreIgnoreCaseOrderByVideoIdDesc(genre);
        } else if (contentType != null && !contentType.isBlank() && !"ALL".equalsIgnoreCase(contentType)) {
            videos = videoRepository.findByContentTypeIgnoreCaseOrderByVideoIdDesc(contentType);
        } else {
            videos = videoRepository.findAllByOrderByVideoIdDesc();
        }

        if ("popular".equalsIgnoreCase(sort)) {
            videos.sort(Comparator.comparingLong((Videos v) -> v.getViewCount() == null ? 0L : v.getViewCount()).reversed());
        } else if ("oldest".equalsIgnoreCase(sort)) {
            videos.sort(Comparator.comparingLong(Videos::getVideoId));
        }
        return videos;
    }

    public List<Videos> getRelatedVideos(Long videoId, String genre) {
        if (genre == null || genre.isBlank()) {
            return videoRepository.findTop10ByOrderByViewCountDesc().stream()
                    .filter(v -> !v.getVideoId().equals(videoId))
                    .limit(6)
                    .toList();
        }
        List<Videos> related = videoRepository.findTop6ByGenreAndVideoIdNotOrderByViewCountDesc(genre, videoId);
        if (related.size() < 4) {
            List<Videos> fallback = new ArrayList<>(related);
            videoRepository.findTop10ByOrderByViewCountDesc().stream()
                    .filter(v -> !v.getVideoId().equals(videoId) && fallback.stream().noneMatch(r -> r.getVideoId().equals(v.getVideoId())))
                    .limit(6 - fallback.size())
                    .forEach(fallback::add);
            return fallback;
        }
        return related;
    }

    public VideoDetailDto getVideoDetailWithLikeCount(Long videoId, String userId) {
        VideoDetailDto dto = videoRepository.findVideoDetailWithLikeCount(videoId, userId);
        if (dto == null) {
            throw new IllegalArgumentException("동영상을 찾을 수 없습니다. ID: " + videoId);
        }

        // Increment view count
        videoRepository.findById(videoId).ifPresent(v -> {
            v.setViewCount((v.getViewCount() == null ? 0L : v.getViewCount()) + 1L);
            videoRepository.save(v);
            dto.setViewCount(v.getViewCount());
        });

        Double avg = videoReviewRepository.findAverageRatingByVideoId(videoId);
        dto.setAverageRating(avg == null ? 0.0 : Math.round(avg * 10.0) / 10.0);
        dto.setReviewCount(videoReviewRepository.countByVideo_VideoId(videoId));

        if (userId != null && !userId.isBlank()) {
            dto.setIsInWatchlist(watchlistRepository.existsByMember_UseridAndVideo_VideoId(userId, videoId));
            viewingHistoryRepository.findByUserIdAndVideoId(userId, videoId)
                    .ifPresent(h -> dto.setLastPositionSeconds(h.getLastPositionSeconds() == null ? 0L : h.getLastPositionSeconds()));
        }
        return dto;
    }

    public Integer addLike(Long videoId, String userId) {
        if (likeRepository.existsByUserIdAndVideoId(userId, videoId)) {
            return 1;
        }
        Videos video = videoRepository.findById(videoId)
                .orElseThrow(() -> new IllegalArgumentException("동영상을 찾을 수 없습니다."));
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("회원을 찾을 수 없습니다."));

        VideoLikes like = new VideoLikes();
        like.setVideo(video);
        like.setUserid(member);
        like.setLiked_at(LocalDateTime.now());
        likeRepository.save(like);
        return 1;
    }

    public Integer cancelLike(Long videoId, String userId) {
        likeRepository.deleteLikeByUserIdAndVideoId(userId, videoId);
        return 0;
    }

    public long getLikesCountByVideoId(Long videoId) {
        return likeRepository.countByVideo_VideoId(videoId);
    }

    public boolean toggleWatchlist(Long videoId, String userId) {
        if (watchlistRepository.existsByMember_UseridAndVideo_VideoId(userId, videoId)) {
            watchlistRepository.deleteByMember_UseridAndVideo_VideoId(userId, videoId);
            return false;
        }
        Videos video = videoRepository.findById(videoId)
                .orElseThrow(() -> new IllegalArgumentException("동영상을 찾을 수 없습니다."));
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("회원을 찾을 수 없습니다."));

        Watchlist item = new Watchlist();
        item.setMember(member);
        item.setVideo(video);
        watchlistRepository.save(item);
        return true;
    }

    public List<Videos> getWatchlistVideos(String userId) {
        return watchlistRepository.findByMember_UseridOrderByAddedAtDesc(userId)
                .stream()
                .map(Watchlist::getVideo)
                .toList();
    }

    public List<Videos> getVideoLikeList(String userId) {
        return likeRepository.getVideoLikeList(userId);
    }

    public ViewingHistory saveOrUpdateProgress(String userId, Long videoId, long currentSeconds, long totalSeconds) {
        Videos video = videoRepository.findById(videoId)
                .orElseThrow(() -> new IllegalArgumentException("동영상을 찾을 수 없습니다."));
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("회원을 찾을 수 없습니다."));

        ViewingHistory history = viewingHistoryRepository.findByUserIdAndVideoId(userId, videoId)
                .orElseGet(() -> {
                    ViewingHistory h = new ViewingHistory();
                    h.setUserid(member);
                    h.setVideo_id(video);
                    return h;
                });

        long safeCurrent = Math.max(0L, currentSeconds);
        long safeTotal = Math.max(0L, totalSeconds);
        int percent = safeTotal > 0 ? (int) Math.min(100, Math.round((safeCurrent * 100.0) / safeTotal)) : 0;

        history.setLastPositionSeconds(safeCurrent);
        history.setTotalDurationSeconds(safeTotal);
        history.setDuration_watched(safeCurrent / 60);
        history.setProgressPercent(percent);
        history.setIs_completed(percent >= 90 ? "Y" : "N");
        history.setViewed_at(new Timestamp(System.currentTimeMillis()));

        return viewingHistoryRepository.save(history);
    }

    public List<ViewingHistory> getViewingHistory(String userId) {
        return viewingHistoryRepository.findByUserIdOrderByViewedAtDesc(userId);
    }

    public void deleteHistoryItem(String userId, Long videoId) {
        viewingHistoryRepository.deleteByUserIdAndVideoId(userId, videoId);
    }

    public void clearHistory(String userId) {
        viewingHistoryRepository.deleteAllByUserId(userId);
    }

    public List<VideoReview> getReviews(Long videoId) {
        return videoReviewRepository.findByVideo_VideoIdOrderByCreatedAtDesc(videoId);
    }

    public VideoReview addReview(Long videoId, String userId, int rating, String content) {
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("별점은 1점에서 5점 사이여야 합니다.");
        }
        if (content == null || content.trim().isEmpty()) {
            throw new IllegalArgumentException("리뷰 내용을 입력해주세요.");
        }
        Videos video = videoRepository.findById(videoId)
                .orElseThrow(() -> new IllegalArgumentException("동영상을 찾을 수 없습니다."));
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("회원을 찾을 수 없습니다."));

        VideoReview review = new VideoReview();
        review.setVideo(video);
        review.setMember(member);
        review.setRating(rating);
        review.setContent(content.trim());
        return videoReviewRepository.save(review);
    }

    public void deleteReview(Long reviewId, String userId, boolean isAdmin) {
        VideoReview review = videoReviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("리뷰를 찾을 수 없습니다."));
        if (!isAdmin && !review.getMember().getUserid().equals(userId)) {
            throw new AccessDeniedException("본인의 리뷰만 삭제할 수 있습니다.");
        }
        videoReviewRepository.delete(review);
    }

    public ResponseEntity<List<Genres>> genresList() {
        return new ResponseEntity<>(genresRepository.findAll(), HttpStatus.OK);
    }

    public List<Genres> getAllGenres() {
        return genresRepository.findAll();
    }
}
