package com.jpaboard.controller;

import com.jpaboard.config.OpaqueIdService;
import com.jpaboard.config.SecurityUtils;
import com.jpaboard.entity.VideoReview;
import com.jpaboard.entity.ViewingHistory;
import com.jpaboard.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * OTT 상호작용 REST API 컨트롤러 (전체 POST 전용 + 암호화 토큰 기반)
 * - 찜 목록 토글, 시청 진행률 자동 저장(이어보기), 시청 기록 삭제, 별점/한줄평 리뷰 CRUD를 제공합니다.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OttApiController {

    private final VideoService videoService;
    private final OpaqueIdService idCipher;

    @PostMapping("/watchlist/toggle")
    public ResponseEntity<Map<String, Object>> toggleWatchlist(@RequestParam("token") String token) {
        Long videoId = idCipher.decryptId(token);
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        boolean added = videoService.toggleWatchlist(videoId, userId);
        return ResponseEntity.ok(Map.of("inWatchlist", added));
    }

    @PostMapping("/history/progress")
    public ResponseEntity<Map<String, Object>> updateProgress(@RequestParam("token") String token,
                                                              @RequestParam long currentSeconds,
                                                              @RequestParam long totalSeconds) {
        Long videoId = idCipher.decryptId(token);
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        ViewingHistory history = videoService.saveOrUpdateProgress(userId, videoId, currentSeconds, totalSeconds);
        Map<String, Object> result = new HashMap<>();
        result.put("progressPercent", history.getProgressPercent());
        result.put("completed", "Y".equals(history.getIs_completed()));
        return ResponseEntity.ok(result);
    }

    @PostMapping("/history/delete")
    public ResponseEntity<Void> deleteHistoryItem(@RequestParam("token") String token) {
        Long videoId = idCipher.decryptId(token);
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        videoService.deleteHistoryItem(userId, videoId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/history/clear")
    public ResponseEntity<Void> clearHistory() {
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        videoService.clearHistory(userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/videos/reviews/list")
    public ResponseEntity<List<Map<String, Object>>> getReviews(@RequestParam("token") String token) {
        Long videoId = idCipher.decryptId(token);
        String currentUserId = SecurityUtils.getCurrentUserId().orElse(null);
        boolean isAdmin = SecurityUtils.isAdmin();

        // Never expose raw reviewId or userid to DevTools; only send encrypted reviewToken + display name
        List<Map<String, Object>> list = videoService.getReviews(videoId).stream().map(r -> {
            Map<String, Object> m = new HashMap<>();
            m.put("token", idCipher.encryptId(r.getReviewId()));
            m.put("rating", r.getRating());
            m.put("content", r.getContent());
            m.put("username", r.getMember().getUsername());
            m.put("createdAt", r.getCreatedAt().toString().substring(0, 10));
            m.put("canDelete", isAdmin || (currentUserId != null && currentUserId.equals(r.getMember().getUserid())));
            return m;
        }).toList();
        return ResponseEntity.ok(list);
    }

    @PostMapping("/videos/reviews/add")
    public ResponseEntity<Map<String, Object>> addReview(@RequestParam("token") String token,
                                                         @RequestParam int rating,
                                                         @RequestParam String content) {
        Long videoId = idCipher.decryptId(token);
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        VideoReview saved = videoService.addReview(videoId, userId, rating, content);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "token", idCipher.encryptId(saved.getReviewId()),
                "rating", saved.getRating()
        ));
    }

    @PostMapping("/reviews/delete")
    public ResponseEntity<Void> deleteReview(@RequestParam("token") String token) {
        Long reviewId = idCipher.decryptId(token);
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        videoService.deleteReview(reviewId, userId, SecurityUtils.isAdmin());
        return ResponseEntity.noContent().build();
    }
}
