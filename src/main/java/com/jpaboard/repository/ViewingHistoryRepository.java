package com.jpaboard.repository;

import com.jpaboard.entity.ViewingHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ViewingHistoryRepository extends JpaRepository<ViewingHistory, Long> {

    @Query("SELECT h FROM ViewingHistory h JOIN FETCH h.video_id WHERE h.userid.userid = :userid ORDER BY h.viewed_at DESC")
    List<ViewingHistory> findByUserIdOrderByViewedAtDesc(@Param("userid") String userid);

    @Query("SELECT h FROM ViewingHistory h WHERE h.userid.userid = :userid AND h.video_id.videoId = :videoId")
    Optional<ViewingHistory> findByUserIdAndVideoId(@Param("userid") String userid, @Param("videoId") Long videoId);

    @Modifying
    @Query("DELETE FROM ViewingHistory h WHERE h.userid.userid = :userid AND h.video_id.videoId = :videoId")
    void deleteByUserIdAndVideoId(@Param("userid") String userid, @Param("videoId") Long videoId);

    @Modifying
    @Query("DELETE FROM ViewingHistory h WHERE h.userid.userid = :userid")
    void deleteAllByUserId(@Param("userid") String userid);

    @Modifying
    @Query("DELETE FROM ViewingHistory h WHERE h.video_id.videoId = :videoId")
    void deleteAllByVideoId(@Param("videoId") Long videoId);
}
