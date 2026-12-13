package kr.yeollimpyo.share;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDateTime;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 상세 주소의 공유 미리보기, sitemap.xml, robots.txt.
 * 검토 초점: 제목·마감일·주최가 미리보기에 들어감, 숨긴 것과 없는 것은 404, 값 이스케이프,
 * 견본과 숨긴 것은 sitemap에 없음.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00",
        "app.web-base-url=https://yeollimpyo.example",
        "app.web.index-html=src/test/resources/share/index.html"
})
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class SharePreviewIT {

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired Clock clock;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM contest").update();
        jdbc.sql("DELETE FROM festival").update();
    }

    long contest(String title, boolean hidden, boolean sample) {
        jdbc.sql("""
                INSERT INTO contest (title, host_name, apply_start, apply_end_date, apply_end_time, progress_mode, hidden_at, is_sample)
                VALUES (?, '과학기술정보통신부', '2026-12-01 00:00:00', '2026-12-20', '18:00:00', 'ONLINE', ?, ?)
                """).params(title, hidden ? LocalDateTime.now(clock) : null, sample).update();
        return jdbc.sql("SELECT id FROM contest WHERE title = ?").param(title).query(Long.class).single();
    }

    long festival(String name) {
        String sido = jdbc.sql("SELECT code FROM region WHERE parent_code IS NULL ORDER BY code LIMIT 1").query(String.class).single();
        jdbc.sql("""
                INSERT INTO festival (name, sido_code, place, road_address, latitude, longitude, start_date, end_date, organizer, source)
                VALUES (?, ?, '시험 광장', '시험로 1', 37.5665000, 126.9780000, '2026-12-24', '2026-12-25', '시험 구청', 'ADMIN')
                """).params(name, sido).update();
        return jdbc.sql("SELECT id FROM festival WHERE name = ?").param(name).query(Long.class).single();
    }

    String html(MvcTestResult result) throws Exception {
        return result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    void aContestPageCarriesTitleDeadlineAndHost() throws Exception {
        long id = contest("AI 활용 공모전", false, false);

        MvcTestResult result = mvc.get().uri("/contests/" + id).exchange();

        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getContentType()).startsWith("text/html");
        String html = html(result);
        assertThat(html).contains("<title>AI 활용 공모전 | 열림표</title>");
        assertThat(html).contains("<meta property=\"og:title\" content=\"AI 활용 공모전\" />");
        assertThat(html).contains("content=\"2026년 12월 20일(일) 18:00 마감 · 주최 과학기술정보통신부\"");
        assertThat(html).contains("<meta property=\"og:url\" content=\"https://yeollimpyo.example/contests/" + id + "\" />");
        assertThat(html).contains("<meta property=\"og:image\" content=\"https://yeollimpyo.example/og-image.png\" />");
        assertThat(html).contains("\"@type\":\"Event\"");
        assertThat(html).contains("\"startDate\":\"2026-12-01T00:00:00+09:00\"");
        assertThat(html).contains("\"endDate\":\"2026-12-20T18:00:00+09:00\"");
        assertThat(html).contains("OnlineEventAttendanceMode");
        assertThat(html).contains("/assets/index-test.js").as("웹 앱은 그대로 뜬다");
    }

    @Test
    void aFestivalPageCarriesPeriodAndPlace() throws Exception {
        long id = festival("시험 겨울 축제");

        String html = html(mvc.get().uri("/festivals/" + id).exchange());

        assertThat(html).contains("<title>시험 겨울 축제 | 열림표</title>");
        assertThat(html).contains("2026년 12월 24일(목) ~ 12월 25일(금)");
        assertThat(html).contains("시험 광장");
        assertThat(html).contains("\"startDate\":\"2026-12-24\"");
        assertThat(html).contains("\"endDate\":\"2026-12-25\"");
        assertThat(html).contains("\"latitude\":37.5665");
        assertThat(html).contains("\"streetAddress\":\"시험로 1\"");
    }

    @Test
    void hiddenAndMissingItemsAre404ButStillOpenTheApp() throws Exception {
        long hidden = contest("숨긴 공모전", true, false);

        for (String uri : new String[] {"/contests/" + hidden, "/contests/999999", "/festivals/999999"}) {
            MvcTestResult result = mvc.get().uri(uri).exchange();
            assertThat(result).hasStatus(404);
            String html = html(result);
            assertThat(html).doesNotContain("숨긴 공모전");
            assertThat(html).contains("noindex");
            assertThat(html).contains("<div id=\"root\"></div>");
        }
    }

    @Test
    void markupInATitleIsEscaped() throws Exception {
        long id = contest("<script>alert(1)</script>\"공모전", false, false);

        String html = html(mvc.get().uri("/contests/" + id).exchange());

        assertThat(html).doesNotContain("<script>alert(1)</script>");
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;&quot;공모전");
    }

    @Test
    void samplesAreMarkedNoindexAndLeftOutOfTheSitemap() throws Exception {
        long real = contest("진짜 공모전", false, false);
        long sample = contest("견본 공모전", false, true);
        long hidden = contest("숨긴 공모전", true, false);
        long festival = festival("시험 겨울 축제");

        assertThat(html(mvc.get().uri("/contests/" + sample).exchange())).contains("noindex");

        MvcTestResult result = mvc.get().uri("/sitemap.xml").exchange();
        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getContentType()).startsWith("application/xml");
        String xml = html(result);
        assertThat(xml).startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        assertThat(xml).contains("<loc>https://yeollimpyo.example/</loc>");
        assertThat(xml).contains("<loc>https://yeollimpyo.example/contests/" + real + "</loc>");
        assertThat(xml).contains("<loc>https://yeollimpyo.example/festivals/" + festival + "</loc>");
        assertThat(xml).doesNotContain("/contests/" + sample + "<");
        assertThat(xml).doesNotContain("/contests/" + hidden + "<");
    }

    @Test
    void robotsKeepsCrawlersOutOfPrivateAreasAndPointsToTheSitemap() throws Exception {
        MvcTestResult result = mvc.get().uri("/robots.txt").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getContentType()).startsWith("text/plain");
        String text = html(result);
        assertThat(text).contains("Disallow: /api/");
        assertThat(text).contains("Disallow: /admin");
        assertThat(text).contains("Disallow: /me");
        assertThat(text).contains("Sitemap: https://yeollimpyo.example/sitemap.xml");
    }
}
