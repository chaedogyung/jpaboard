package com.jpaboard.repository;

import com.jpaboard.entity.Videos;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VideoRepository extends JpaRepository<Videos, Long>, VideoRepositoryCustom {
    List<Videos> findAllByOrderByVideoIdDesc();
    List<Videos> findByFeaturedTrueOrderByVideoIdDesc();
    List<Videos> findTop10ByOrderByViewCountDesc();
    List<Videos> findByGenreIgnoreCaseOrderByVideoIdDesc(String genre);
    List<Videos> findByContentTypeIgnoreCaseOrderByVideoIdDesc(String contentType);
    List<Videos> findTop6ByGenreAndVideoIdNotOrderByViewCountDesc(String genre, Long videoId);
}
