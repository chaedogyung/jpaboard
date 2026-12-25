package com.jpaboard.controller;

import com.jpaboard.config.SecurityUtils;
import com.jpaboard.constant.Role;
import com.jpaboard.dto.MemberFormDto;
import com.jpaboard.entity.Member;
import com.jpaboard.service.MemberService;
import com.jpaboard.service.VideoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 회원 인증 및 프로필 컨트롤러
 * - 회원가입 시 MemberFormDto 검증 및 BCrypt 해싱(권한은 항상 ROLE_USER 고정)을 수행합니다.
 */
@Controller
@RequestMapping("/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;
    private final VideoService videoService;
    private final BCryptPasswordEncoder bCryptPasswordEncoder;

    @GetMapping("/newReg")
    public String memberForm(Model model) {
        model.addAttribute("memberFormDto", new MemberFormDto());
        return "member/memberForm";
    }

    @PostMapping("/new")
    public String newMember(@Valid @ModelAttribute("memberFormDto") MemberFormDto formDto,
                            BindingResult bindingResult,
                            Model model,
                            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "member/memberForm";
        }

        try {
            Member member = Member.builder()
                    .userid(formDto.getUserid().trim())
                    .username(formDto.getUsername().trim())
                    .useremail(formDto.getUseremail().trim().toLowerCase())
                    .userpass(bCryptPasswordEncoder.encode(formDto.getUserpass()))
                    .useraddress(formDto.getUseraddress())
                    .role(Role.USER)
                    .build();
            memberService.saveMember(member);
            redirectAttributes.addFlashAttribute("successMessage", "회원가입이 완료되었습니다. 로그인해주세요!");
            return "redirect:/members/login";
        } catch (IllegalStateException e) {
            model.addAttribute("errorMessage", e.getMessage());
            return "member/memberForm";
        }
    }

    @GetMapping("/login")
    public String loginMember() {
        return "member/memberLoginForm";
    }

    @GetMapping("/login/error")
    public String loginError(Model model) {
        model.addAttribute("loginErrorMsg", "이메일(아이디) 또는 비밀번호를 확인해주세요.");
        return "member/memberLoginForm";
    }

    @GetMapping("/profile")
    public String profile(Model model) {
        Member member = SecurityUtils.getCurrentMember()
                .orElseThrow(() -> new IllegalStateException("로그인이 필요합니다."));
        String uid = member.getUserid();
        model.addAttribute("member", member);
        model.addAttribute("watchlistCount", videoService.getWatchlistVideos(uid).size());
        model.addAttribute("likedCount", videoService.getVideoLikeList(uid).size());
        model.addAttribute("historyCount", videoService.getViewingHistory(uid).size());
        model.addAttribute("recentHistory", videoService.getViewingHistory(uid).stream().limit(4).toList());
        return "member/profile";
    }
}
