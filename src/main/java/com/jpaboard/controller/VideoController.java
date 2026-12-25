package com.jpaboard.controller;

import com.jpaboard.config.OpaqueIdService;
import com.jpaboard.config.SecurityUtils;
import com.jpaboard.config.StreamTokenService;
import com.jpaboard.dto.VideoDetailDto;
import com.jpaboard.entity.Genres;
import com.jpaboard.entity.Videos;
import com.jpaboard.service.FileStorageService;
import com.jpaboard.service.VideoService;
import com.jpaboard.service.VideoTranscodeService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

@Controller
@RequestMapping("/user")
@RequiredArgsConstructor
public class VideoController {

    private final VideoService videoService;
    private final FileStorageService fileStorageService;
    private final VideoTranscodeService videoTranscodeService;
    private final OpaqueIdService idCipher;
    private final StreamTokenService streamTokenService;

    /**
     * 관리자 전용 동영상 등록 화면 진입
     */
    @GetMapping("/video/newReg")
    public String videoForm(Model model) {
        model.addAttribute("genres", videoService.getAllGenres());
        return "video/videoForm";
    }

    /**
     * 관리자 전용 동영상 신규 업로드 및 DB 등록 처리
     */
    @PostMapping("/video/new")
    public String uploadVideo(
            @RequestParam("videoFile") MultipartFile videoFile,
            @RequestParam(value = "subtitles", required = false) MultipartFile subtitle,
            @RequestParam(value = "thumbnailFile", required = false) MultipartFile thumbnailFile,
            @RequestParam("title") String title,
            @RequestParam(value = "description", required = false, defaultValue = "") String description,
            @RequestParam("genre") String genre,
            @RequestParam(value = "release_date", required = false) String releaseDateStr,
            @RequestParam("duration") Integer duration,
            @RequestParam(value = "language", required = false, defaultValue = "한국어") String language,
            @RequestParam(value = "age_rating", required = false, defaultValue = "12+") String ageRating,
            @RequestParam(value = "contentType", required = false, defaultValue = "MOVIE") String contentType,
            @RequestParam(value = "director", required = false, defaultValue = "") String director,
            @RequestParam(value = "castMembers", required = false, defaultValue = "") String castMembers,
            @RequestParam(value = "videoQuality", required = false, defaultValue = "FHD 1080p") String videoQuality,
            @RequestParam(value = "featured", required = false, defaultValue = "false") boolean featured,
            Model model,
            RedirectAttributes redirectAttributes) {
        try {
            if (videoFile == null || videoFile.isEmpty()) {
                model.addAttribute("error", "동영상 파일은 필수입니다.");
                model.addAttribute("genres", videoService.getAllGenres());
                return "video/videoForm";
            }
            Date releaseDate = parseDate(releaseDateStr);
            Videos saved = videoService.saveVideo(
                    videoFile, subtitle, thumbnailFile,
                    title.trim(), description, genre, releaseDate, duration,
                    language, ageRating, contentType, director, castMembers, videoQuality, featured
            );
            redirectAttributes.addFlashAttribute("successMessage", "콘텐츠 '" + saved.getTitle() + "' 이(가) 등록되었습니다.");
            return "redirect:/user/video/manage";
        } catch (IllegalArgumentException | ParseException | IOException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("genres", videoService.getAllGenres());
            return "video/videoForm";
        }
    }

    @PostMapping("/video/editForm")
    public String editVideoForm(@RequestParam("token") String token, Model model) {
        Long videoId = idCipher.decryptId(token);
        model.addAttribute("video", videoService.getVideoEntity(videoId));
        model.addAttribute("videoToken", idCipher.encryptId(videoId));
        model.addAttribute("genres", videoService.getAllGenres());
        return "video/videoEditForm";
    }

    @PostMapping("/video/edit")
    public String updateVideo(
            @RequestParam("token") String token,
            @RequestParam("title") String title,
            @RequestParam(value = "description", required = false, defaultValue = "") String description,
            @RequestParam("genre") String genre,
            @RequestParam(value = "release_date", required = false) String releaseDateStr,
            @RequestParam("duration") Integer duration,
            @RequestParam(value = "language", required = false, defaultValue = "한국어") String language,
            @RequestParam(value = "age_rating", required = false, defaultValue = "12+") String ageRating,
            @RequestParam(value = "contentType", required = false, defaultValue = "MOVIE") String contentType,
            @RequestParam(value = "director", required = false, defaultValue = "") String director,
            @RequestParam(value = "castMembers", required = false, defaultValue = "") String castMembers,
            @RequestParam(value = "videoQuality", required = false, defaultValue = "FHD 1080p") String videoQuality,
            @RequestParam(value = "featured", required = false, defaultValue = "false") boolean featured,
            @RequestParam(value = "thumbnailFile", required = false) MultipartFile thumbnailFile,
            @RequestParam(value = "subtitles", required = false) MultipartFile subtitle,
            RedirectAttributes redirectAttributes) {
        try {
            Long videoId = idCipher.decryptId(token);
            Date releaseDate = parseDate(releaseDateStr);
            videoService.updateVideo(videoId, title.trim(), description, genre, releaseDate, duration,
                    language, ageRating, contentType, director, castMembers, videoQuality, featured,
                    thumbnailFile, subtitle);
            redirectAttributes.addFlashAttribute("successMessage", "콘텐츠가 수정되었습니다.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "수정 실패: " + e.getMessage());
        }
        return "redirect:/user/video/manage";
    }

    @PostMapping("/video/delete")
    public String deleteVideo(@RequestParam("token") String token, RedirectAttributes redirectAttributes) {
        Long videoId = idCipher.decryptId(token);
        videoService.deleteVideo(videoId);
        redirectAttributes.addFlashAttribute("successMessage", "콘텐츠가 삭제되었습니다.");
        return "redirect:/user/video/manage";
    }

    @GetMapping("/video/list")
    public String getVideoListDefault(Model model) {
        return renderVideoList(null, null, "latest", model);
    }

    @PostMapping("/video/list")
    public String getVideoListFiltered(
            @RequestParam(value = "genre", required = false) String genre,
            @RequestParam(value = "type", required = false) String type,
            @RequestParam(value = "sort", required = false, defaultValue = "latest") String sort,
            Model model) {
        return renderVideoList(genre, type, sort, model);
    }

    private String renderVideoList(String genre, String type, String sort, Model model) {
        model.addAttribute("videos", videoService.getVideosFiltered(genre, type, sort));
        model.addAttribute("genres", videoService.getAllGenres());
        model.addAttribute("selectedGenre", (genre == null || genre.isBlank()) ? "ALL" : genre);
        model.addAttribute("selectedType", (type == null || type.isBlank()) ? "ALL" : type);
        model.addAttribute("selectedSort", (sort == null || sort.isBlank()) ? "latest" : sort);
        return "video/videoList";
    }

    /**
     * 동영상 상세 시청 화면 (POST 전용 + AES 암호화 토큰 복호화)
     * - URL에 원본 videoId를 노출하지 않고, 비호환 코덱(HEVC/MKV 등) 여부를 판별해 HLS 스트리밍을 자동 활성화합니다.
     */
    @PostMapping("/video/watch")
    public String watchVideo(@RequestParam("token") String token, HttpServletRequest request, Model model) {
        Long videoId = idCipher.decryptId(token);
        String userId = SecurityUtils.getCurrentUserId().orElse(null);
        VideoDetailDto videoDetail = videoService.getVideoDetailWithLikeCount(videoId, userId);

        boolean useHls = false;
        try {
            Path p = fileStorageService.loadSafePath("videos", videoDetail.getVideoUrl());
            useHls = Files.exists(p) && !videoTranscodeService.isBrowserCompatible(p);
        } catch (Exception ignored) {
        }

        // 세션+User-Agent 바인딩 단기 서명 스트림 토큰 발급 (원본 파일명 비노출)
        String streamToken = streamTokenService.issueToken("videos", videoDetail.getVideoUrl(), request);

        model.addAttribute("video", videoDetail);
        model.addAttribute("videoToken", idCipher.encryptId(videoId));
        model.addAttribute("streamToken", streamToken);
        model.addAttribute("useHls", useHls);
        model.addAttribute("relatedVideos", videoService.getRelatedVideos(videoId, videoDetail.getGenre()));
        model.addAttribute("isAuthenticated", userId != null);
        return "video/videoDetail";
    }

    @PostMapping("/like")
    @ResponseBody
    public ResponseEntity<Integer> addLike(@RequestParam("token") String token) {
        Long videoId = idCipher.decryptId(token);
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        return ResponseEntity.ok(videoService.addLike(videoId, userId));
    }

    @PostMapping("/cancelLike")
    @ResponseBody
    public ResponseEntity<Integer> cancelLike(@RequestParam("token") String token) {
        Long videoId = idCipher.decryptId(token);
        String userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        return ResponseEntity.ok(videoService.cancelLike(videoId, userId));
    }

    @PostMapping("/likeCount")
    @ResponseBody
    public ResponseEntity<Long> likeCount(@RequestParam("token") String token) {
        Long videoId = idCipher.decryptId(token);
        return ResponseEntity.ok(videoService.getLikesCountByVideoId(videoId));
    }

    @PostMapping("/genres")
    @ResponseBody
    public ResponseEntity<List<Genres>> genresList() {
        return videoService.genresList();
    }

    @GetMapping("/video/manage")
    public String getVideoManageList(Model model) {
        model.addAttribute("videos", videoService.getAllVideos());
        return "video/videoManageList";
    }

    private Date parseDate(String dateStr) throws ParseException {
        if (dateStr == null || dateStr.isBlank()) {
            return new Date();
        }
        return new SimpleDateFormat("yyyy-MM-dd").parse(dateStr);
    }
}
