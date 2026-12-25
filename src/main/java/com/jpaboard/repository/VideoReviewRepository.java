package com.jpaboard.repository;

import com.jpaboard.entity.VideoReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface VideoReviewRepository extends JpaRepository<VideoReview, Long> {
    List<VideoReview> findByVideo_VideoIdOrderByCreatedAtDesc(Long videoId);
    long countByVideo_VideoId(Long videoId);

    @Query("SELECT COALESCE(AVG(r.rating), 0.0) FROM VideoReview r WHERE r.video.videoId = :videoId")
    Double findAverageRatingByVideoId(@Param("videoId") Long videoId);

    void deleteByVideo_VideoId(Long videoId);
}
