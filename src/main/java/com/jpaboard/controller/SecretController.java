package com.jpaboard.controller;

import com.jpaboard.config.OpaqueIdService;
import com.jpaboard.config.StreamTokenService;
import com.jpaboard.entity.Secret_videos;
import com.jpaboard.service.FileStorageService;
import com.jpaboard.service.SecretVideoService;
import com.jpaboard.service.VideoService;
import com.jpaboard.service.VideoTranscodeService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;

@Controller
@RequestMapping("/secret")
@RequiredArgsConstructor
public class SecretController {

    private final SecretVideoService secretVideoService;
    private final VideoService videoService;
    private final FileStorageService fileStorageService;
    private final VideoTranscodeService videoTranscodeService;
    private final OpaqueIdService idCipher;
    private final StreamTokenService streamTokenService;

    @GetMapping("/video/newReg")
    public String videoForm(Model model) {
        model.addAttribute("genres", videoService.getAllGenres());
        return "secret/secretVideoForm";
    }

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
            @RequestParam(value = "age_rating", required = false, defaultValue = "19+") String ageRating,
            Model model,
            RedirectAttributes redirectAttributes) {
        try {
            Date releaseDate = (releaseDateStr == null || releaseDateStr.isBlank())
                    ? new Date()
                    : new SimpleDateFormat("yyyy-MM-dd").parse(releaseDateStr);
            secretVideoService.saveVideo(videoFile, subtitle, thumbnailFile,
                    title.trim(), description, genre, releaseDate, duration, language, ageRating);
            redirectAttributes.addFlashAttribute("successMessage", "시크릿 동영상이 등록되었습니다.");
            return "redirect:/secret/video/manage";
        } catch (Exception e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("genres", videoService.getAllGenres());
            return "secret/secretVideoForm";
        }
    }

    /**
     * 시크릿 채널 동영상 목록 화면 (ROLE_SECRET 전용)
     */
    @GetMapping("/video/list")
    public String getVideoList(Model model) {
        model.addAttribute("videos", secretVideoService.getAllVideos());
        return "secret/secretVideoList";
    }

    /**
     * 시크릿 동영상 상세 시청 화면 (ROLE_SECRET 전용, POST + 암호화 토큰)
     * - x265/HEVC/MKV/AVI 영상인 경우 자동으로 VOD HLS 스트리밍으로 전환합니다.
     */
    @PostMapping("/video/watch")
    public String watchSecretVideo(@RequestParam("token") String token, HttpServletRequest request, Model model) {
        Long videoId = idCipher.decryptId(token);
        Secret_videos video = secretVideoService.getVideoById(videoId);
        String videoFileName = FileStorageService.extractBaseFilename(video.getVideo_url());
        boolean useHls = false;
        try {
            Path p = fileStorageService.loadSafePath("secret-videos", videoFileName);
            useHls = Files.exists(p) && !videoTranscodeService.isBrowserCompatible(p);
        } catch (Exception ignored) {
        }

        String streamToken = streamTokenService.issueToken("secret-videos", videoFileName, request);

        model.addAttribute("video", video);
        model.addAttribute("useHls", useHls);
        model.addAttribute("streamToken", streamToken);
        String subFile = FileStorageService.extractBaseFilename(video.getSubtitle_file_path());
        model.addAttribute("subtitleFileName", subFile.toLowerCase().endsWith(".vtt") ? subFile : null);
        model.addAttribute("thumbnailFileName", FileStorageService.extractBaseFilename(video.getThumbnail_url()));
        model.addAttribute("relatedVideos", secretVideoService.getAllVideos().stream()
                .filter(v -> !v.getVideo_id().equals(videoId))
                .limit(12)
                .toList());
        return "secret/secretVideoDetail";
    }

    @GetMapping("/video/manage")
    public String getVideoManageList(Model model) {
        model.addAttribute("videos", secretVideoService.getAllVideos());
        return "secret/secretVideoManageList";
    }

    @PostMapping("/video/delete")
    public String deleteSecretVideo(@RequestParam("token") String token, RedirectAttributes redirectAttributes) {
        Long videoId = idCipher.decryptId(token);
        secretVideoService.deleteVideo(videoId);
        redirectAttributes.addFlashAttribute("successMessage", "시크릿 동영상이 삭제되었습니다.");
        return "redirect:/secret/video/manage";
    }
}
