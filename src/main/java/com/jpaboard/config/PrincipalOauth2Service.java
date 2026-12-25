package com.jpaboard.config;

import com.jpaboard.config.oauth.PrincipalDetails;
import com.jpaboard.constant.Role;
import com.jpaboard.entity.Member;
import com.jpaboard.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PrincipalOauth2Service extends DefaultOAuth2UserService {

    private final MemberRepository memberRepository;
    private final BCryptPasswordEncoder bCryptPasswordEncoder;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oauth2User = super.loadUser(userRequest);

        String provider = userRequest.getClientRegistration().getRegistrationId();
        String providerId = oauth2User.getAttribute("sub");
        String username = oauth2User.getAttribute("name");
        String useremail = oauth2User.getAttribute("email");
        String userid = provider + "_" + providerId;

        Member memberEntity = memberRepository.findByUserid(userid);
        if (memberEntity == null && useremail != null) {
            memberEntity = memberRepository.findByUseremail(useremail);
        }

        if (memberEntity == null) {
            log.info("Creating new OAuth2 member for provider={}", provider);
            String randomPassword = bCryptPasswordEncoder.encode(UUID.randomUUID().toString());
            memberEntity = Member.builder()
                    .userid(userid)
                    .username(username != null ? username : userid)
                    .useremail(useremail != null ? useremail : userid + "@oauth.local")
                    .userpass(randomPassword)
                    .role(Role.USER)
                    .provider(provider)
                    .providerId(providerId)
                    .build();
            memberRepository.save(memberEntity);
        }

        return new PrincipalDetails(memberEntity, oauth2User.getAttributes());
    }
}
