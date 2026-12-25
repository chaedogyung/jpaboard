package com.jpaboard.controller;

import com.jpaboard.config.OpaqueIdService;
import com.jpaboard.config.SecurityUtils;
import com.jpaboard.service.CustomerInquiryService;
import com.jpaboard.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 사용자 개인화 페이지 컨트롤러
 * - 내 찜 목록/좋아요, 시청 기록, 고객센터(FAQ + 1:1 문의 및 관리자 답변) 화면을 제공합니다.
 */
@Controller
@RequestMapping("/like")
@RequiredArgsConstructor
public class VideoLikesController {

    private final VideoService videoService;
    private final CustomerInquiryService inquiryService;
    private final OpaqueIdService idCipher;

    @GetMapping("/video/favoriteVideo")
    public String getFavoriteVideoList(Model model) {
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        model.addAttribute("watchlistVideos", videoService.getWatchlistVideos(userId));
        model.addAttribute("likedVideos", videoService.getVideoLikeList(userId));
        return "sidePage/videoFavorite";
    }

    @GetMapping("/video/history")
    public String getVideoHistory(Model model) {
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        model.addAttribute("histories", videoService.getViewingHistory(userId));
        return "sidePage/videoHistory";
    }

    @GetMapping("/customer/center")
    public String getVideoContact(Model model) {
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        boolean isAdmin = SecurityUtils.isAdmin();
        model.addAttribute("inquiries", isAdmin ? inquiryService.getAllInquiries() : inquiryService.getUserInquiries(userId));
        model.addAttribute("isAdmin", isAdmin);
        return "sidePage/inquryVideo";
    }

    @PostMapping("/customer/inquiry")
    public String submitInquiry(@RequestParam("category") String category,
                                @RequestParam("title") String title,
                                @RequestParam("content") String content,
                                RedirectAttributes redirectAttributes) {
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        if (title == null || title.isBlank() || content == null || content.isBlank()) {
            redirectAttributes.addFlashAttribute("errorMessage", "제목과 내용을 모두 입력해주세요.");
            return "redirect:/like/customer/center";
        }
        inquiryService.createInquiry(userId, category, title.trim(), content.trim());
        redirectAttributes.addFlashAttribute("successMessage", "1:1 문의가 정상적으로 접수되었습니다.");
        return "redirect:/like/customer/center";
    }

    @PostMapping("/customer/admin/answer")
    public String answerInquiry(@RequestParam("token") String token,
                                @RequestParam("answer") String answer,
                                RedirectAttributes redirectAttributes) {
        if (!SecurityUtils.isAdmin()) {
            redirectAttributes.addFlashAttribute("errorMessage", "관리자만 답변할 수 있습니다.");
            return "redirect:/like/customer/center";
        }
        Long inquiryId = idCipher.decryptId(token);
        inquiryService.answerInquiry(inquiryId, answer.trim());
        redirectAttributes.addFlashAttribute("successMessage", "답변이 등록되었습니다.");
        return "redirect:/like/customer/center";
    }
}
