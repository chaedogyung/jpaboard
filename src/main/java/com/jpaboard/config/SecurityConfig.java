package com.jpaboard.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.session.HttpSessionEventPublisher;

/**
 * Spring Security 전역 보안 설정
 * - CSP/보안 헤더, 세션 고정 공격 방지, 역할별 접근 제어(ADMIN/SECRET/USER), CSRF 보호 및 POST 로그아웃을 구성합니다.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    @Bean
    public BCryptPasswordEncoder encodePwd() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CustomAuthenticationFailureHandler customAuthenticationFailureHandler() {
        return new CustomAuthenticationFailureHandler();
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   PrincipalOauth2Service principalOauth2Service,
                                                   SessionSecurityFilter sessionSecurityFilter) throws Exception {
        return http
                .addFilterAfter(sessionSecurityFilter, SecurityContextHolderFilter.class)
                .headers(headers -> headers
                        .frameOptions(frame -> frame.sameOrigin())
                        .contentTypeOptions(cto -> {})
                        .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=()"))
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; " +
                                "script-src 'self' 'unsafe-inline' https://code.jquery.com https://cdn.jsdelivr.net https://cdn.plyr.io; " +
                                "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://cdn.plyr.io https://fonts.googleapis.com; " +
                                "font-src 'self' https://fonts.gstatic.com data:; " +
                                "img-src 'self' data: blob: https:; " +
                                "media-src 'self' blob:; " +
                                "worker-src 'self' blob:; " +
                                "connect-src 'self'; " +
                                "object-src 'none'; " +
                                "base-uri 'self'; " +
                                "frame-ancestors 'self'"
                        ))
                )
                .sessionManagement(session -> session
                        .sessionFixation(fix -> fix.newSession())
                        .maximumSessions(1)
                        .expiredUrl("/members/login?expired=true")
                )
                .authorizeHttpRequests(auth -> auth
                        // Static resources & health check
                        .requestMatchers("/css/**", "/js/**", "/img/**", "/favicon.ico", "/error", "/actuator/health").permitAll()
                        // Public media streaming endpoints (HTML5 <video>/<img>/HLS require GET)
                        .requestMatchers(HttpMethod.GET, "/media/thumbnail/**", "/media/video/**", "/media/hls/**", "/media/subtitle/**").permitAll()
                        // Secret media & pages strictly restricted to ROLE_SECRET only
                        .requestMatchers("/secret/**", "/media/secret/**").hasRole("SECRET")
                        // Admin-only video management & inquiry admin endpoints
                        .requestMatchers(
                                "/user/video/manage",
                                "/user/video/newReg",
                                "/user/video/new",
                                "/user/video/editForm",
                                "/user/video/edit",
                                "/user/video/delete",
                                "/like/customer/admin/**"
                        ).hasRole("ADMIN")
                        // Public browsing & authentication pages
                        .requestMatchers(
                                "/",
                                "/members/login",
                                "/members/login/error",
                                "/members/newReg",
                                "/members/new",
                                "/integratedSearch",
                                "/user/video/list",
                                "/user/video/watch",
                                "/user/genres",
                                "/user/likeCount",
                                "/api/videos/reviews/list",
                                "/board/boardList"
                        ).permitAll()
                        // Authenticated user routes
                        .requestMatchers("/user/**", "/like/**", "/api/**", "/board/**", "/members/profile/**").authenticated()
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/members/login")
                        .loginProcessingUrl("/login")
                        .defaultSuccessUrl("/", false)
                        .usernameParameter("username")
                        .failureHandler(customAuthenticationFailureHandler())
                )
                .oauth2Login(oauth2 -> oauth2
                        .loginPage("/members/login")
                        .userInfoEndpoint(userInfo -> userInfo.userService(principalOauth2Service))
                        .defaultSuccessUrl("/", false)
                        .failureHandler(customAuthenticationFailureHandler())
                )
                .logout(logout -> logout
                        .logoutUrl("/members/logout")
                        .logoutSuccessUrl("/")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("NOVA_SID", "JSESSIONID")
                )
                .build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
