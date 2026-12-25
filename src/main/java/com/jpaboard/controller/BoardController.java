package com.jpaboard.controller;

import com.jpaboard.config.OpaqueIdService;
import com.jpaboard.config.SecurityUtils;
import com.jpaboard.dto.SearchDto;
import com.jpaboard.entity.BoardFile;
import com.jpaboard.entity.BoardVO;
import com.jpaboard.entity.Member;
import com.jpaboard.entity.MpReply;
import com.jpaboard.service.BoardFileService;
import com.jpaboard.service.BoardService;
import com.jpaboard.service.FileStorageService;
import com.jpaboard.service.ReplyService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 커뮤니티 게시판 컨트롤러
 * - 게시글/댓글 작성·수정·삭제 시 서버 세션의 인증 사용자와 작성자 일치 여부를 검증하며,
 * - 상세 조회·수정·삭제·첨부파일 다운로드는 POST + 암호화 토큰으로 처리합니다.
 */
@Controller
@RequestMapping("/board")
@RequiredArgsConstructor
public class BoardController {

    private static final Logger logger = LoggerFactory.getLogger(BoardController.class);
    private final BoardService boardService;
    private final ReplyService replyService;
    private final BoardFileService boardFileService;
    private final FileStorageService fileStorageService;
    private final OpaqueIdService idCipher;

    @GetMapping("/writeView")
    public String writeView(Model model) {
        Member member = SecurityUtils.getCurrentMember()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        model.addAttribute("writerDisplay", member.getUsername());
        return "board/writeView";
    }

    @PostMapping("/writeReg")
    public String writeReg(@Valid BoardVO boardVO,
                           BindingResult bindingResult,
                           @RequestParam(value = "file", required = false) MultipartFile[] file,
                           Model model) {
        Member member = SecurityUtils.getCurrentMember()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        if (bindingResult.hasErrors()) {
            model.addAttribute("writerDisplay", member.getUsername());
            return "board/writeView";
        }
        try {
            boardService.saveBoard(boardVO, file, member.getUserid());
        } catch (Exception e) {
            model.addAttribute("errorMessage", e.getMessage());
            model.addAttribute("writerDisplay", member.getUsername());
            return "board/writeView";
        }
        return "redirect:/board/boardList";
    }

    @PostMapping("/boardUpdateView")
    public String boardUpdateView(@RequestParam("token") String token, Model model) {
        Long bno = idCipher.decryptId(token);
        Member member = SecurityUtils.getCurrentMember()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        BoardVO boardVO = boardService.readWithFiles(bno);
        if (!SecurityUtils.isAdmin()
                && !boardVO.getWriter().equals(member.getUserid())
                && !boardVO.getWriter().equals(member.getUseremail())) {
            throw new AccessDeniedException("본인의 게시글만 수정할 수 있습니다.");
        }

        model.addAttribute("updateView", boardVO);
        model.addAttribute("boardToken", idCipher.encryptId(bno));
        return "board/updateView";
    }

    @PostMapping("/boardUpdate")
    public String boardUpdate(@RequestParam("token") String token,
                              @RequestParam("title") String title,
                              @RequestParam("content") String content,
                              @RequestParam(value = "file", required = false) MultipartFile[] files,
                              Model model) {
        Long bno = idCipher.decryptId(token);
        Member member = SecurityUtils.getCurrentMember()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        BoardVO boardVO = new BoardVO();
        boardVO.setBno(bno);
        boardVO.setTitle(title);
        boardVO.setContent(content);
        boardVO.setWriter(member.getUserid());
        try {
            boardService.boardUpdate(boardVO, files, null, null,
                    member.getUserid(), member.getUseremail(), SecurityUtils.isAdmin());
        } catch (Exception e) {
            logger.error("boardUpdate error", e);
        }
        return "redirect:/board/boardList";
    }

    @PostMapping("/boardDelete")
    public String boardDelete(@RequestParam("token") String token) {
        Long bno = idCipher.decryptId(token);
        Member member = SecurityUtils.getCurrentMember()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        boardService.deleteBoard(bno, member.getUserid(), member.getUseremail(), SecurityUtils.isAdmin());
        return "redirect:/board/boardList";
    }

    @GetMapping("/boardList")
    public String boardListDefault(Model model) {
        return renderBoardList(0, new SearchDto(), model);
    }

    @PostMapping("/boardList")
    public String boardListPost(@RequestParam(value = "page", defaultValue = "0") int page,
                                SearchDto searchDto,
                                Model model) {
        return renderBoardList(page, searchDto, model);
    }

    private String renderBoardList(int page, SearchDto searchDto, Model model) {
        int safePage = Math.max(0, page);
        Page<BoardVO> boardList = boardService.boardList(
                PageRequest.of(safePage, 10, Sort.by(Sort.Direction.DESC, "bno")),
                searchDto
        );
        int totalPages = boardList.getTotalPages();
        int startPage = Math.max(0, safePage - 4);
        int endPage = Math.max(0, Math.min(totalPages - 1, safePage + 4));

        model.addAttribute("list", boardList.getContent());
        model.addAttribute("currentPage", safePage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("startPage", startPage);
        model.addAttribute("endPage", endPage);
        model.addAttribute("searchDto", searchDto);
        return "board/boardList";
    }

    @PostMapping("/readView")
    public String readView(@RequestParam("token") String token, Model model) {
        Long bno = idCipher.decryptId(token);
        Member member = SecurityUtils.getCurrentMember().orElse(null);
        BoardVO read = boardService.read(bno);

        boolean canModify = SecurityUtils.isAdmin()
                || (member != null && (read.getWriter().equals(member.getUserid()) || read.getWriter().equals(member.getUseremail())));

        model.addAttribute("file", boardService.findFilesByBno(bno));
        model.addAttribute("read", read);
        model.addAttribute("boardToken", idCipher.encryptId(bno));
        model.addAttribute("canModify", canModify);
        return "board/readView";
    }

    @PostMapping("/replyWrite")
    @ResponseBody
    public ResponseEntity<String> replyWrite(@RequestParam("token") String token,
                                             @RequestParam String reContent) {
        Long bno = idCipher.decryptId(token);
        Member member = SecurityUtils.getCurrentMember()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        replyService.saveReply(bno, member.getUseremail(), reContent);
        return ResponseEntity.status(HttpStatus.CREATED).body("OK");
    }

    @PostMapping("/replyList")
    @ResponseBody
    public ResponseEntity<List<Map<String, Object>>> replyList(@RequestParam("token") String token) {
        Long bno = idCipher.decryptId(token);
        Member member = SecurityUtils.getCurrentMember().orElse(null);
        boolean isAdmin = SecurityUtils.isAdmin();

        BoardVO board = new BoardVO();
        board.setBno(bno);
        List<MpReply> replies = replyService.getRepliesByBoard(board);

        // Hide raw reRno & mask raw email in DevTools JSON; expose encrypted token + canDelete
        List<Map<String, Object>> result = replies.stream().map(r -> {
            Map<String, Object> m = new HashMap<>();
            m.put("token", idCipher.encryptId(r.getReRno()));
            m.put("reContent", r.getReContent());
            m.put("reWriter", maskEmail(r.getReWriter()));
            m.put("reRegDate", r.getReRegDate() != null ? r.getReRegDate().toString().substring(0, 10) : "");
            boolean owner = member != null && (r.getReWriter().equals(member.getUseremail()) || r.getReWriter().equals(member.getUserid()));
            m.put("canDelete", isAdmin || owner);
            return m;
        }).toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/replyDelete")
    @ResponseBody
    public ResponseEntity<String> replyDelete(@RequestParam("token") String token) {
        Long reRno = idCipher.decryptId(token);
        Member member = SecurityUtils.getCurrentMember()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        replyService.deleteReply(reRno, member.getUseremail(), member.getUserid(), SecurityUtils.isAdmin());
        return ResponseEntity.ok("OK");
    }

    @PostMapping("/fileDown")
    public void fileDown(@RequestParam("token") String token, HttpServletResponse response) throws IOException {
        Long fileNo = idCipher.decryptId(token);
        BoardFile boFile = boardFileService.getFile(fileNo);
        Path safePath = fileStorageService.loadSafePath("board", boFile.getStoredFileName());
        if (!Files.exists(safePath) || !Files.isRegularFile(safePath)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "파일이 존재하지 않습니다.");
            return;
        }

        String encodedFileName = URLEncoder.encode(boFile.getOrgFileName(), StandardCharsets.UTF_8)
                .replaceAll("\\+", "%20");
        response.setContentType("application/octet-stream");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encodedFileName);
        response.setHeader("Content-Length", String.valueOf(Files.size(safePath)));
        Files.copy(safePath, response.getOutputStream());
    }

    private String maskEmail(String raw) {
        if (raw == null || !raw.contains("@")) return raw;
        int at = raw.indexOf('@');
        if (at <= 2) return "***" + raw.substring(at);
        return raw.substring(0, 2) + "***" + raw.substring(at);
    }
}
