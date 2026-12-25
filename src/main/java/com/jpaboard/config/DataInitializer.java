package com.jpaboard.config;

import com.jpaboard.constant.Role;
import com.jpaboard.entity.*;
import com.jpaboard.repository.*;
import com.jpaboard.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final MemberRepository memberRepository;
    private final GenresRepository genresRepository;
    private final VideoRepository videoRepository;
    private final SecretVideoRepository secretVideoRepository;
    private final ViewingHistoryRepository viewingHistoryRepository;
    private final WatchlistRepository watchlistRepository;
    private final LikeRepository likeRepository;
    private final VideoReviewRepository videoReviewRepository;
    private final BoardRepository boardRepository;
    private final CustomerInquiryRepository customerInquiryRepository;
    private final FileStorageService fileStorageService;
    private final BCryptPasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) throws Exception {
        if (memberRepository.count() > 0) {
            return;
        }
        log.info("Initializing NOVA OTT seed data and demo media assets...");

        // 1. Seed Users
        Member admin = memberRepository.save(Member.builder()
                .userid("admin")
                .username("관리자")
                .useremail("admin@ott.com")
                .userpass(passwordEncoder.encode("Admin1234!"))
                .useraddress("서울특별시 강남구")
                .role(Role.ADMIN)
                .build());

        Member user = memberRepository.save(Member.builder()
                .userid("user")
                .username("김노바")
                .useremail("user@ott.com")
                .userpass(passwordEncoder.encode("User1234!"))
                .useraddress("서울특별시 마포구")
                .role(Role.USER)
                .build());

        memberRepository.save(Member.builder()
                .userid("secret")
                .username("VIP 시크릿")
                .useremail("secret@ott.com")
                .userpass(passwordEncoder.encode("Secret1234!"))
                .useraddress("서울특별시 서초구")
                .role(Role.SECRET)
                .build());

        // 2. Seed Genres
        String[][] genreList = {
                {"SF", "SF"},
                {"ACTION", "액션"},
                {"THRILLER", "스릴러"},
                {"DRAMA", "드라마"},
                {"ANIME", "애니메이션"},
                {"DOCU", "다큐멘터리"},
                {"COMEDY", "코미디"}
        };
        for (String[] g : genreList) {
            Genres entity = new Genres();
            entity.setGenrecode(g[0]);
            entity.setGenrename(g[1]);
            genresRepository.save(entity);
        }

        // 3. Create sample VTT subtitle
        String sampleVtt = """
                WEBVTT

                00:00:00.500 --> 00:00:04.500
                [NOVA OTT] 고화질 스트리밍 데모 영상입니다.

                00:00:05.000 --> 00:00:09.500
                HTTP Range 스트리밍과 이어보기, 별점 리뷰가 모두 정상 동작합니다.

                00:00:10.000 --> 00:00:14.500
                지금 바로 원하는 콘텐츠를 자유롭게 감상해보세요!
                """;
        writeTextAsset("subtitles", "demo-ko.vtt", sampleVtt);
        writeTextAsset("secret-subtitles", "secret-ko.vtt", sampleVtt);

        // 4. Seed Videos with custom cinematic SVG posters
        List<Videos> seededVideos = List.of(
                createVideo("네오 서울 2099", "사이버네틱 메가시티로 변모한 2099년 서울, AI 통제망의 비밀을 파헤치는 특수 수사관의 추격전.",
                        "SF", "MOVIE", "박지훈", "이서준, 한유진, 김도현", "4K UHD", 138, "한국어", "15+", true, 15420L, "#0f172a", "#e50914", "poster-neo-seoul.svg"),
                createVideo("미드나잇 프로토콜", "국가 기밀 서버가 해킹당한 단 12시간, 암호 해독가와 현장 요원이 펼치는 숨 막히는 첩보 스릴러.",
                        "스릴러", "SERIES", "최민석", "정해원, 송지아", "4K UHD", 58, "한국어", "15+", true, 12890L, "#1e1b4b", "#f97316", "poster-midnight.svg"),
                createVideo("별빛 너머의 항해", "인류 최후의 탐사선 노바호가 미지의 외계 행성계에서 마주한 놀라운 문명의 흔적.",
                        "SF", "MOVIE", "김태윤", "강민호, 윤서아", "4K UHD", 146, "한국어", "12+", true, 18340L, "#020617", "#38bdf8", "poster-starlight.svg"),
                createVideo("블레이드 런: 제로", "지하 격투 리그에서 전설로 불리던 전직 특수부대원이 동생을 구하기 위해 다시 검을 든다.",
                        "액션", "MOVIE", "이강철", "마동석, 조현우", "FHD 1080p", 118, "한국어", "19+", false, 9870L, "#1c1917", "#dc2626", "poster-blade.svg"),
                createVideo("라스트 스테이션", "폭설로 고립된 마지막 기차역, 7명의 승객 중 단 한 명의 범인을 찾아야 하는 밀실 추리극.",
                        "스릴러", "MOVIE", "윤재호", "김수현, 박은빈", "FHD 1080p", 112, "한국어", "15+", false, 8420L, "#111827", "#8b5cf6", "poster-station.svg"),
                createVideo("겨울의 피아노", "서로 다른 상처를 안고 작은 바닷가 마을에 모인 음악가들이 만들어내는 따뜻한 치유의 선율.",
                        "드라마", "SERIES", "정유미", "이도현, 고윤정", "FHD 1080p", 64, "한국어", "12+", false, 11200L, "#0c4a6e", "#f43f5e", "poster-piano.svg"),
                createVideo("사이버 아카데미", "가상현실 전투 리그의 정점을 노리는 소년과 AI 파트너의 성장과 우정을 그린 하이엔드 애니메이션.",
                        "애니메이션", "SERIES", "사토 켄지", "성우 김민수, 박지영", "4K UHD", 24, "일본어/한국어", "12+", false, 14110L, "#312e81", "#ec4899", "poster-cyber-anime.svg"),
                createVideo("심해의 기록", "지구상에서 가장 깊은 마리아나 해구 10,000m 아래, 빛이 닿지 않는 미지의 생태계를 4K로 담다.",
                        "다큐멘터리", "MOVIE", "데이비드 킴", "내레이션 김상중", "4K UHD", 86, "한국어/영어", "ALL", false, 6530L, "#042f2e", "#14b8a6", "poster-deepsea.svg"),
                createVideo("오피스 히어로즈", "평범한 스타트업 개발자들이 갑작스럽게 초능력을 얻으며 벌어지는 좌충우돌 오피스 코미디.",
                        "코미디", "SERIES", "장진우", "유재명, 안재홍", "FHD 1080p", 45, "한국어", "12+", false, 7890L, "#422006", "#eab308", "poster-office.svg"),
                createVideo("섀도우 헌터", "도시의 어둠 속에서 범죄 조직을 소탕하는 익명의 자경단과 그를 쫓는 베테랑 형사의 대결.",
                        "액션", "SERIES", "류승완", "황정민, 이정재", "4K UHD", 52, "한국어", "15+", false, 16200L, "#18181b", "#ef4444", "poster-shadow.svg")
        );

        List<Videos> savedVideos = videoRepository.saveAll(seededVideos);

        // 5. Seed Secret Video
        createSvgPoster("secret-thumbnails", "secret-poster-1.svg", "VIP 디렉터스 컷", "SECRET · 4K UHD", "#271406", "#f59e0b");
        Secret_videos sv = new Secret_videos();
        sv.setTitle("VIP 디렉터스 컷: 미공개 에피소드");
        sv.setDescription("시크릿 권한 회원에게만 독점 공개되는 감독판 미공개 스페셜 에피소드입니다.");
        sv.setGenre("스릴러");
        sv.setRelease_date(new Date());
        sv.setDuration(42);
        sv.setLanguage("한국어");
        sv.setAge_rating("19+");
        sv.setThumbnail_url("secret-poster-1.svg");
        sv.setVideo_url("secret-demo.mp4");
        sv.setSubtitle_file_path("secret-ko.vtt");
        secretVideoRepository.save(sv);

        // 6. Seed Watchlist, Likes, Viewing History & Reviews for demo user
        Videos v1 = savedVideos.get(0);
        Videos v2 = savedVideos.get(1);
        Videos v3 = savedVideos.get(2);

        Watchlist w1 = new Watchlist();
        w1.setMember(user);
        w1.setVideo(v1);
        watchlistRepository.save(w1);

        Watchlist w2 = new Watchlist();
        w2.setMember(user);
        w2.setVideo(v3);
        watchlistRepository.save(w2);

        VideoLikes l1 = new VideoLikes();
        l1.setUserid(user);
        l1.setVideo(v1);
        likeRepository.save(l1);

        ViewingHistory h1 = new ViewingHistory();
        h1.setUserid(user);
        h1.setVideo_id(v1);
        h1.setLastPositionSeconds(7L);
        h1.setTotalDurationSeconds(15L);
        h1.setProgressPercent(47);
        h1.setDuration_watched(1L);
        h1.setIs_completed("N");
        h1.setViewed_at(new Timestamp(System.currentTimeMillis()));
        viewingHistoryRepository.save(h1);

        ViewingHistory h2 = new ViewingHistory();
        h2.setUserid(user);
        h2.setVideo_id(v2);
        h2.setLastPositionSeconds(11L);
        h2.setTotalDurationSeconds(15L);
        h2.setProgressPercent(73);
        h2.setDuration_watched(1L);
        h2.setIs_completed("N");
        h2.setViewed_at(new Timestamp(System.currentTimeMillis() - 3600_000));
        viewingHistoryRepository.save(h2);

        VideoReview r1 = new VideoReview();
        r1.setVideo(v1);
        r1.setMember(user);
        r1.setRating(5);
        r1.setContent("영상미와 사운드가 압도적입니다! 한국 SF 영화의 새 지평을 열었네요.");
        videoReviewRepository.save(r1);

        VideoReview r2 = new VideoReview();
        r2.setVideo(v1);
        r2.setMember(admin);
        r2.setRating(4);
        r2.setContent("후반부 반전이 정말 인상 깊었습니다. 4K로 보시길 추천합니다.");
        videoReviewRepository.save(r2);

        // 7. Seed Community Board Posts
        BoardVO b1 = new BoardVO();
        b1.setTitle("[공지] NOVA OTT 플랫폼 리뉴얼 및 보안 강화 안내");
        b1.setContent("안녕하세요 NOVA OTT입니다.\n\n새로운 다크 시네마 UI, HTTP Range 고속 스트리밍, 자동 이어보기, 찜 목록, 별점 리뷰 기능이 추가되었습니다. 즐거운 감상 되세요!");
        b1.setWriter(admin.getUserid());
        b1.setHit(42L);
        boardRepository.save(b1);

        BoardVO b2 = new BoardVO();
        b2.setTitle("네오 서울 2099 보신 분들 결말 해석 같이 해요!");
        b2.setContent("마지막 장면에서 AI 코어가 꺼진 게 아니라 사실 주인공과 동기화된 거 아닌가요? 다른 분들 의견이 궁금합니다.");
        b2.setWriter(user.getUserid());
        b2.setHit(19L);
        boardRepository.save(b2);

        // 8. Seed Customer Inquiry
        CustomerInquiry inq = new CustomerInquiry();
        inq.setMember(user);
        inq.setCategory("콘텐츠 요청");
        inq.setTitle("4K 다큐멘터리 시리즈 더 추가해주세요!");
        inq.setContent("심해의 기록 너무 재밌게 봤습니다. 우주 다큐멘터리도 추가해주시면 감사하겠습니다.");
        inq.setAnswer("소중한 의견 감사합니다! 다음 달 신규 라인업에 우주 다큐멘터리 3편이 추가될 예정입니다.");
        inq.setStatus("ANSWERED");
        inq.setAnsweredAt(LocalDateTime.now());
        customerInquiryRepository.save(inq);

        log.info("NOVA OTT seed data initialization complete.");
    }

    private Videos createVideo(String title, String desc, String genre, String type, String director,
                               String cast, String quality, int duration, String lang, String age,
                               boolean featured, long views, String bg1, String bg2, String posterFile) throws IOException {
        createSvgPoster("thumbnails", posterFile, title, genre + " · " + quality, bg1, bg2);

        Videos v = new Videos();
        v.setTitle(title);
        v.setDescription(desc);
        v.setGenre(genre);
        v.setContentType(type);
        v.setDirector(director);
        v.setCastMembers(cast);
        v.setVideoQuality(quality);
        v.setDuration(duration);
        v.setLanguage(lang);
        v.setAge_rating(age);
        v.setRelease_date(new Date());
        v.setFeatured(featured);
        v.setViewCount(views);
        v.setThumbnail_url(posterFile);
        v.setVideo_url("demo-trailer.mp4");
        v.setSubtitle_file_path("demo-ko.vtt");
        return v;
    }

    private void createSvgPoster(String subDir, String filename, String title, String subtitle, String c1, String c2) throws IOException {
        String safeTitle = escapeXml(title);
        String safeSub = escapeXml(subtitle);
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 450" width="800" height="450">
                  <defs>
                    <linearGradient id="g" x1="0%%" y1="0%%" x2="100%%" y2="100%%">
                      <stop offset="0%%" stop-color="%s"/>
                      <stop offset="100%%" stop-color="%s"/>
                    </linearGradient>
                    <radialGradient id="glow" cx="75%%" cy="25%%" r="60%%">
                      <stop offset="0%%" stop-color="#ffffff" stop-opacity="0.22"/>
                      <stop offset="100%%" stop-color="#000000" stop-opacity="0"/>
                    </radialGradient>
                  </defs>
                  <rect width="800" height="450" fill="url(#g)"/>
                  <rect width="800" height="450" fill="url(#glow)"/>
                  <circle cx="670" cy="110" r="160" fill="#ffffff" fill-opacity="0.06"/>
                  <circle cx="130" cy="370" r="210" fill="#000000" fill-opacity="0.22"/>
                  <rect x="48" y="42" width="112" height="32" rx="6" fill="#000000" fill-opacity="0.45"/>
                  <text x="104" y="63" text-anchor="middle" fill="#ffffff" font-family="sans-serif" font-size="14" font-weight="800" letter-spacing="1.5">NOVA OTT</text>
                  <text x="48" y="330" fill="#ffffff" font-family="sans-serif" font-size="44" font-weight="900">%s</text>
                  <text x="48" y="376" fill="#e2e8f0" font-family="sans-serif" font-size="20" font-weight="600" opacity="0.9">%s</text>
                </svg>
                """.formatted(c1, c2, safeTitle, safeSub);
        writeTextAsset(subDir, filename, svg);
    }

    private void writeTextAsset(String subDir, String filename, String content) throws IOException {
        Path dir = fileStorageService.resolveSubDir(subDir);
        Files.createDirectories(dir);
        Path target = dir.resolve(filename).normalize();
        Files.writeString(target, content, StandardCharsets.UTF_8);
    }

    private String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
