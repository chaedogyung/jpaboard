package com.jpaboard.config;

import com.jpaboard.config.oauth.PrincipalDetails;
import com.jpaboard.constant.Role;
import com.jpaboard.entity.Member;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<Member> getCurrentMember() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return Optional.empty();
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof PrincipalDetails details && details.getMember() != null) {
            return Optional.of(details.getMember());
        }
        return Optional.empty();
    }

    public static Optional<String> getCurrentUserId() {
        return getCurrentMember().map(Member::getUserid);
    }

    public static boolean isAdmin() {
        return getCurrentMember()
                .map(m -> m.getRole() == Role.ADMIN)
                .orElse(false);
    }
}
