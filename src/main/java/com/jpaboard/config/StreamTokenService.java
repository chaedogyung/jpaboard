package com.jpaboard.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 동영상 다운로더(크롬 확장 프로그램 등) 및 무단 핫링크 방지용
 * 단기 만료 서명 스트림 토큰(AES-GCM + 세션/User-Agent 바인딩) 및 속도 제한 서비스
 */
@Component
@RequiredArgsConstructor
public class StreamTokenService {

    private static final long TOKEN_TTL_SECONDS = 30 * 60; // 30분 유효 (재생 중 갱신 가능)
    private static final int MAX_REQUESTS_PER_WINDOW = 25; // 10초당 최대 25요청 (다운로더 병렬 폭주 차단)
    private static final long WINDOW_MILLIS = 10_000L;

    private final OpaqueIdService idCipher;
    private final Map<String, RateWindow> rateWindows = new ConcurrentHashMap<>();

    private static class RateWindow {
        volatile long windowStart;
        final AtomicInteger count = new AtomicInteger(0);

        RateWindow(long now) {
            this.windowStart = now;
        }
    }

    /**
     * 현재 세션과 브라우저 User-Agent에 바인딩된 단기 서명 스트림 토큰 발급
     */
    public String issueToken(String category, String filename, HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        String sessionId = session.getId();
        String uaHash = shortHash(request.getHeader("User-Agent"));
        long exp = Instant.now().getEpochSecond() + TOKEN_TTL_SECONDS;
        String payload = category + "|" + filename + "|" + sessionId + "|" + uaHash + "|" + exp;
        return idCipher.encrypt(payload);
    }

    /**
     * 스트림 토큰의 무결성·만료시간·세션 일치·User-Agent 일치를 검증하고 허용된 파일명을 반환
     */
    public String validateAndExtractFilename(String token, String expectedCategory, HttpServletRequest request) {
        if (token == null || token.isBlank()) {
            throw new SecurityException("스트림 인증 토큰이 필요합니다.");
        }
        String plain = idCipher.decrypt(token);
        String[] parts = plain.split("\\|");
        if (parts.length != 5) {
            throw new SecurityException("유효하지 않은 스트림 토큰 형식입니다.");
        }

        String category = parts[0];
        String filename = parts[1];
        String tokenSessionId = parts[2];
        String tokenUaHash = parts[3];
        long exp = Long.parseLong(parts[4]);

        if (!expectedCategory.equals(category)) {
            throw new SecurityException("허용되지 않은 미디어 카테고리 접근입니다.");
        }
        if (Instant.now().getEpochSecond() > exp) {
            throw new SecurityException("스트림 토큰이 만료되었습니다. 페이지를 새로고침해주세요.");
        }

        HttpSession session = request.getSession(false);
        if (session == null || !tokenSessionId.equals(session.getId())) {
            throw new SecurityException("세션이 일치하지 않아 스트리밍이 차단되었습니다.");
        }

        String currentUaHash = shortHash(request.getHeader("User-Agent"));
        if (!tokenUaHash.equals(currentUaHash)) {
            throw new SecurityException("클라이언트 환경이 변경되어 스트리밍이 차단되었습니다.");
        }

        return filename;
    }

    /**
     * 대량 병렬 다운로드 확장 프로그램(FetchV, IDM 등)의 과도한 세그먼트 수집을 차단하는 속도 제한
     */
    public boolean allowRequest(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        String key = (session != null ? session.getId() : request.getRemoteAddr());
        long now = System.currentTimeMillis();

        RateWindow window = rateWindows.computeIfAbsent(key, k -> new RateWindow(now));
        synchronized (window) {
            if (now - window.windowStart > WINDOW_MILLIS) {
                window.windowStart = now;
                window.count.set(1);
                return true;
            }
            return window.count.incrementAndGet() <= MAX_REQUESTS_PER_WINDOW;
        }
    }

    /**
     * 주소창 직접 입력(navigate) 및 알려진 외부 다운로더 User-Agent 차단 검증
     */
    public boolean isSuspiciousDownloaderRequest(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        if (ua == null || ua.isBlank()) {
            return true;
        }
        String lowerUa = ua.toLowerCase();
        if (lowerUa.contains("yt-dlp") || lowerUa.contains("youtube-dl")
                || lowerUa.contains("wget") || lowerUa.contains("aria2")
                || lowerUa.contains("idm") || lowerUa.contains("jdownloader")
                || lowerUa.contains("ffmpeg") || lowerUa.contains("python-requests")) {
            return true;
        }
        // 주소창에 미디어 URL을 직접 붙여넣어 다운로드 시도하는 경우 차단
        String fetchMode = request.getHeader("Sec-Fetch-Mode");
        if ("navigate".equalsIgnoreCase(fetchMode)) {
            return true;
        }
        // 외부 사이트에서의 핫링크 차단
        String fetchSite = request.getHeader("Sec-Fetch-Site");
        if (fetchSite != null && !"same-origin".equalsIgnoreCase(fetchSite) && !"none".equalsIgnoreCase(fetchSite)) {
            return true;
        }
        return false;
    }

    public static String shortHash(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(d).substring(0, 16);
        } catch (Exception e) {
            return "unknown";
        }
    }
}
