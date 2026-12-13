package kr.yeollimpyo.feedback;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.ObjectMapper;

/** 로그인 없이 받는 두 주소: 의견과 사용 기록. 검토 초점은 횟수 제한과 받는 값의 크기·종류. */
@SpringBootTest(properties = "app.environment=local")
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class FeedbackAndUsageIT {

    static final String ANON = "3f0c2a52-7d1e-4b8a-9d55-0a2f6c1b7e10";

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired StringRedisTemplate redis;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM feedback").update();
        jdbc.sql("DELETE FROM usage_event").update();
        redis.execute((RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
    }

    @Test
    void feedbackIsStoredAsPlainTextWithoutASender() {
        assertThat(post("/api/v1/feedback", Map.of("message", "  <b>초등 필터</b>가 편해요 ", "found", "PARTLY")))
                .hasStatus(204);
        assertThat(post("/api/v1/feedback", Map.of("message", "선택형 답 없이"))).hasStatus(204);

        var rows = jdbc.sql("SELECT message, choice_answer, status FROM feedback ORDER BY id").query().listOfRows();
        assertThat(rows.get(0)).containsEntry("message", "<b>초등 필터</b>가 편해요")
                .containsEntry("choice_answer", "PARTLY").containsEntry("status", "NEW");
        assertThat(rows.get(1).get("choice_answer")).isNull();
    }

    @Test
    void feedbackRejectsEmptyTooLongAndUnknownAnswers() {
        assertThat(post("/api/v1/feedback", Map.of("message", "   "))).hasStatus(400);
        assertThat(post("/api/v1/feedback", Map.of("message", "가".repeat(501)))).hasStatus(400);
        assertThat(post("/api/v1/feedback", Map.of("message", "좋아요", "found", "MAYBE"))).hasStatus(400);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM feedback").query(Long.class).single()).isZero();
    }

    @Test
    void theSixthFeedbackInAnHourIsRefused() {
        for (int i = 0; i < 5; i++) {
            assertThat(post("/api/v1/feedback", Map.of("message", "의견 " + i))).hasStatus(204);
        }
        MvcTestResult sixth = post("/api/v1/feedback", Map.of("message", "의견 6"));
        assertThat(sixth).hasStatus(429);
        assertThat(sixth.getResponse().getHeader("Retry-After")).isNotNull();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM feedback").query(Long.class).single()).isEqualTo(5);
    }

    @Test
    void usageEventsAreStoredInABatch() {
        assertThat(post("/api/v1/events", Map.of("anonId", ANON, "events", List.of(
                Map.of("type", "FILTER_APPLY", "props", Map.of("kind", "contests", "filter", "schoolLevel")),
                Map.of("type", "DETAIL_VIEW"))))).hasStatus(204);

        var rows = jdbc.sql("SELECT anon_id, type, CAST(props AS CHAR) AS props FROM usage_event ORDER BY id")
                .query().listOfRows();
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("anon_id", ANON).containsEntry("type", "FILTER_APPLY");
        assertThat((String) rows.get(0).get("props")).contains("schoolLevel");
        assertThat(rows.get(1).get("props")).isNull();
    }

    @Test
    void landingTagsAreAcceptedOnlyInTheAgreedShape() {
        assertThat(post("/api/v1/events", Map.of("anonId", ANON, "events", List.of(
                Map.of("type", "LANDING", "props", Map.of("source", "notify", "medium", "email")))))).hasStatus(204);
        assertThat(post("/api/v1/events", Map.of("anonId", ANON, "events", List.of(
                Map.of("type", "LANDING", "props", Map.of("source", "<script>alert(1)</script>")))))).hasStatus(400);
        assertThat(post("/api/v1/events", Map.of("anonId", ANON, "events", List.of(
                Map.of("type", "LANDING", "props", Map.of("source", "Friend")))))).hasStatus(400);
    }

    @Test
    void usageEventsRejectUnknownTypesBadIdsAndOversizedValues() {
        Map<String, Object> ok = Map.of("type", "DETAIL_VIEW");
        assertThat(post("/api/v1/events", Map.of("anonId", "member-42", "events", List.of(ok)))).hasStatus(400);
        assertThat(post("/api/v1/events", Map.of("anonId", ANON, "events", List.of()))).hasStatus(400);
        assertThat(post("/api/v1/events", Map.of("anonId", ANON, "events", List.of(Map.of("type", "EMAIL"))))).hasStatus(400);
        assertThat(post("/api/v1/events", Map.of("anonId", ANON, "events",
                List.of(Map.of("type", "DETAIL_VIEW", "props", Map.of("q", "가".repeat(101))))))).hasStatus(400);
        assertThat(post("/api/v1/events", Map.of("anonId", ANON, "events",
                java.util.Collections.nCopies(21, ok)))).hasStatus(400);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM usage_event").query(Long.class).single()).isZero();
    }

    MvcTestResult post(String uri, Map<String, ?> body) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).exchange();
    }
}
