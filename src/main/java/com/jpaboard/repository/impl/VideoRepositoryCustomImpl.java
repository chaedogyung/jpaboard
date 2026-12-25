package com.jpaboard.repository.impl;

import com.jpaboard.dto.SearchDto;
import com.jpaboard.dto.VideoDetailDto;
import com.jpaboard.entity.QVideoLikes;
import com.jpaboard.entity.QVideos;
import com.jpaboard.entity.VideoLikes;
import com.jpaboard.entity.Videos;
import com.jpaboard.repository.VideoRepositoryCustom;
import com.querydsl.core.Tuple;
import com.querydsl.jpa.impl.JPAQueryFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class VideoRepositoryCustomImpl implements VideoRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public VideoDetailDto findVideoDetailWithLikeCount(Long videoId, String userId) {
        QVideos video = QVideos.videos;
        QVideoLikes like = QVideoLikes.videoLikes;

        Videos entity = queryFactory
                .selectFrom(video)
                .where(video.videoId.eq(videoId))
                .fetchOne();

        if (entity == null) {
            return null;
        }

        Long likeCount = queryFactory
                .select(like.like_id.count())
                .from(like)
                .where(like.video.videoId.eq(videoId))
                .fetchOne();

        int isLiked = 0;
        if (userId != null && !userId.isBlank()) {
            Integer exists = queryFactory
                    .selectOne()
                    .from(like)
                    .where(like.video.videoId.eq(videoId)
                            .and(like.userid.userid.eq(userId)))
                    .fetchFirst();
            isLiked = exists != null ? 1 : 0;
        }

        VideoDetailDto dto = new VideoDetailDto();
        dto.setVideoId(entity.getVideoId());
        dto.setTitle(entity.getTitle());
        dto.setVideoUrl(com.jpaboard.service.FileStorageService.extractBaseFilename(entity.getVideo_url()));
        String subFile = com.jpaboard.service.FileStorageService.extractBaseFilename(entity.getSubtitle_file_path());
        dto.setSubtitleFilePath(subFile.toLowerCase().endsWith(".vtt") ? subFile : null);
        dto.setThumbnailUrl(com.jpaboard.service.FileStorageService.extractBaseFilename(entity.getThumbnail_url()));
        dto.setReleaseDate(entity.getRelease_date());
        dto.setDuration(entity.getDuration());
        dto.setAgeRating(entity.getAge_rating());
        dto.setGenre(entity.getGenre());
        dto.setLanguage(entity.getLanguage());
        dto.setDescription(entity.getDescription());
        dto.setDirector(entity.getDirector());
        dto.setCastMembers(entity.getCastMembers());
        dto.setVideoQuality(entity.getVideoQuality());
        dto.setContentType(entity.getContentType());
        dto.setViewCount(entity.getViewCount() == null ? 0L : entity.getViewCount());
        dto.setLikeCount(likeCount == null ? 0L : likeCount);
        dto.setIsLikedByUser(isLiked);
        dto.setIsInWatchlist(false);
        dto.setAverageRating(0.0);
        dto.setReviewCount(0L);
        dto.setLastPositionSeconds(0L);
        return dto;
    }

    @Override
    public List<Tuple> integratedSearch1(SearchDto search) {
        QVideos video = QVideos.videos;
        String keyword = (search != null && search.getFullSearch() != null) ? search.getFullSearch().trim() : "";

        return queryFactory
                .select(
                        video.videoId,
                        video.title,
                        video.description
                )
                .from(video)
                .where(keyword.isEmpty() ? null :
                        video.title.containsIgnoreCase(keyword)
                                .or(video.description.containsIgnoreCase(keyword))
                                .or(video.genre.containsIgnoreCase(keyword)))
                .orderBy(video.videoId.desc())
                .fetch();
    }

    @Override
    public VideoLikes selectFavVideo(Long videoId, String userId) {
        QVideoLikes vL = QVideoLikes.videoLikes;
        return queryFactory
                .selectFrom(vL)
                .where(vL.video.videoId.eq(videoId)
                        .and(vL.userid.userid.eq(userId)))
                .fetchFirst();
    }
}
