package com.jpaboard.service;

import com.jpaboard.config.oauth.PrincipalDetails;
import com.jpaboard.entity.Member;
import com.jpaboard.repository.MemberRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@Transactional
@RequiredArgsConstructor
public class MemberService implements UserDetailsService {

    private final MemberRepository memberRepository;

    public Member saveMember(Member member) {
        validateDuplicateMember(member);
        return memberRepository.save(member);
    }

    private void validateDuplicateMember(Member member) {
        Member findMember = memberRepository.findByUseremail(member.getUseremail());
        if (findMember != null) {
            throw new IllegalStateException("이미 가입된 이메일입니다.");
        }

        Member findId = memberRepository.findByUserid(member.getUserid());
        if (findId != null) {
            throw new IllegalStateException("이미 사용 중인 아이디입니다.");
        }
    }

    public Member findByUserId(String userId) {
        return memberRepository.findByUserid(userId);
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        if (username == null || username.isBlank()) {
            throw new UsernameNotFoundException("아이디 또는 이메일을 입력해주세요.");
        }
        String trimmed = username.trim();
        Member member = memberRepository.findByUseremail(trimmed);
        if (member == null) {
            member = memberRepository.findByUserid(trimmed);
        }
        if (member == null) {
            throw new UsernameNotFoundException("사용자를 찾을 수 없습니다: " + trimmed);
        }
        return new PrincipalDetails(member);
    }
}
