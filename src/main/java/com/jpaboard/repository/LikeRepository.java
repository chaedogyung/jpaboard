package com.jpaboard.repository;

import com.jpaboard.entity.VideoLikes;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface LikeRepository extends JpaRepository<VideoLikes, Long>, LikeRepositoryCustom {

    long countByVideo_VideoId(Long videoId);

    @Query("SELECT COUNT(l) > 0 FROM VideoLikes l WHERE l.userid.userid = :userid AND l.video.videoId = :videoId")
    boolean existsByUserIdAndVideoId(@Param("userid") String userid, @Param("videoId") Long videoId);

    @Query("SELECT l FROM VideoLikes l JOIN FETCH l.video WHERE l.userid.userid = :userid ORDER BY l.liked_at DESC")
    List<VideoLikes> findByUserIdOrderByLikedAtDesc(@Param("userid") String userid);

    @Modifying
    @Query("DELETE FROM VideoLikes l WHERE l.video.videoId = :videoId")
    void deleteAllByVideoId(@Param("videoId") Long videoId);
}
