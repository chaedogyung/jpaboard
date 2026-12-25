package com.jpaboard.controller;

import com.jpaboard.config.SecurityUtils;
import com.jpaboard.dto.SearchDto;
import com.jpaboard.entity.BoardVO;
import com.jpaboard.entity.Videos;
import com.jpaboard.entity.ViewingHistory;
import com.jpaboard.service.MainService;
import com.jpaboard.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.*;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class MainController {

    private final MainService mainService;
    private final VideoService videoService;

    /**
     * 메인 페이지 진입 화면
     * - 대표 히어로 배너, 이어보기(로그인 시), 인기 TOP 10, 장르별 추천 캐러셀 데이터를 조회해 렌더링합니다.
     */
    @GetMapping("/")
    public String main(Model model) {
        List<Videos> allVideos = videoService.getAllVideos();
        List<Videos> featuredVideos = videoService.getFeaturedVideos();
        List<Videos> trendingVideos = videoService.getTrendingVideos();

        Map<String, List<Videos>> genreGroups = allVideos.stream()
                .filter(v -> v.getGenre() != null && !v.getGenre().isBlank())
                .collect(Collectors.groupingBy(Videos::getGenre, LinkedHashMap::new, Collectors.toList()));

        List<ViewingHistory> continueWatching = SecurityUtils.getCurrentUserId()
                .map(videoService::getViewingHistory)
                .orElse(Collections.emptyList());

        model.addAttribute("featuredVideos", featuredVideos);
        model.addAttribute("trendingVideos", trendingVideos);
        model.addAttribute("recentVideos", allVideos.stream().limit(12).toList());
        model.addAttribute("genreGroups", genreGroups);
        model.addAttribute("continueWatching", continueWatching);
        model.addAttribute("genres", videoService.getAllGenres());
        return "main";
    }

    /**
     * 통합 검색 처리 (POST 전용 - URL에 검색어 노출 방지)
     * - 동영상(제목·설명·장르·감독·출연진)과 커뮤니티 게시글을 동시에 검색합니다.
     */
    @PostMapping("/integratedSearch")
    public String mainSearch(SearchDto search, Model model) {
        String keyword = (search != null && search.getFullSearch() != null) ? search.getFullSearch().trim() : "";

        Map<String, Object> modelMap = mainService.integratedSearch(search);
        Object obj = modelMap.get("board");
        List<BoardVO> boardVOList = new ArrayList<>();
        if (obj instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof BoardVO b) {
                    boardVOList.add(b);
                }
            }
        }

        List<Videos> matchedVideos = videoService.getAllVideos().stream()
                .filter(v -> keyword.isEmpty()
                        || (v.getTitle() != null && v.getTitle().toLowerCase().contains(keyword.toLowerCase()))
                        || (v.getDescription() != null && v.getDescription().toLowerCase().contains(keyword.toLowerCase()))
                        || (v.getGenre() != null && v.getGenre().toLowerCase().contains(keyword.toLowerCase()))
                        || (v.getDirector() != null && v.getDirector().toLowerCase().contains(keyword.toLowerCase()))
                        || (v.getCastMembers() != null && v.getCastMembers().toLowerCase().contains(keyword.toLowerCase())))
                .toList();

        model.addAttribute("keyword", keyword);
        model.addAttribute("integratedSearch", boardVOList);
        model.addAttribute("integratedSearchVideos", matchedVideos);
        return "integratedSearch";
    }
}
