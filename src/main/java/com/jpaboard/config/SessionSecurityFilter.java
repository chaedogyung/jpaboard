package com.jpaboard.config;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 세션 하이재킹(쿠키 탈취) 방어 필터
 * - 인증된 세션에 최초 접속 시의 브라우저 User-Agent 및 클라이언트 IP 지문을 바인딩합니다.
 * - 탈취된 세션 쿠키로 다른 브라우저나 다른 IP에서 접근 시 세션을 즉시 무효화하고 강제 로그아웃합니다.
 */
@Slf4j
@Component
public class SessionSecurityFilter implements Filter {

    private static final String SESSION_FINGERPRINT_ATTR = "NOVA_SESSION_FP";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (request instanceof HttpServletRequest httpReq && response instanceof HttpServletResponse httpRes) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            HttpSession session = httpReq.getSession(false);

            if (session != null && auth != null && auth.isAuthenticated()
                    && !"anonymousUser".equals(auth.getPrincipal())) {
                String currentFp = computeFingerprint(httpReq);
                Object savedFp = session.getAttribute(SESSION_FINGERPRINT_ATTR);

                if (savedFp == null) {
                    session.setAttribute(SESSION_FINGERPRINT_ATTR, currentFp);
                } else if (!savedFp.equals(currentFp)) {
                    log.warn("Possible session hijacking detected! Invalidating session for user={}", auth.getName());
                    session.invalidate();
                    SecurityContextHolder.clearContext();
                    httpRes.sendRedirect("/members/login?hijack=true");
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }

    private String computeFingerprint(HttpServletRequest req) {
        String ua = req.getHeader("User-Agent");
        String ip = req.getRemoteAddr();
        return StreamTokenService.shortHash((ua == null ? "" : ua) + "|" + (ip == null ? "" : ip));
    }
}
