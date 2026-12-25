package com.jpaboard.repository;

import com.jpaboard.entity.Watchlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WatchlistRepository extends JpaRepository<Watchlist, Long> {
    List<Watchlist> findByMember_UseridOrderByAddedAtDesc(String userid);
    Optional<Watchlist> findByMember_UseridAndVideo_VideoId(String userid, Long videoId);
    boolean existsByMember_UseridAndVideo_VideoId(String userid, Long videoId);
    void deleteByMember_UseridAndVideo_VideoId(String userid, Long videoId);
    void deleteByVideo_VideoId(Long videoId);
}
