package kr.yeollimpyo.linkcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.LocalDateTime;
import kr.yeollimpyo.admin.application.AdminAuthService;
import kr.yeollimpyo.linkcheck.SafeLinkProbe.Outcome;
import kr.yeollimpyo.linkcheck.SafeLinkProbe.Result;
import kr.yeollimpyo.support.AdminFixture;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 하루 한 번 링크 점검과 죽은 링크 목록.
 * 검토 초점: 실패가 쌓이고 살아나면 0으로 돌아옴, 숨긴 것과 끝난 것은 요청을 보내지 않음,
 * 한 링크에서 예외가 나도 나머지는 계속 점검, 목록은 관리자만.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00"
})
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class LinkCheckIT {

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired StringRedisTemplate redis;
    @Autowired AdminAuthService auth;
    @Autowired Clock clock;
    @Autowired LinkCheckService service;
    @MockitoBean SafeLinkProbe probe;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM admin_audit_log").update();
        jdbc.sql("DELETE FROM admin_user").update();
        jdbc.sql("DELETE FROM contest").update();
        jdbc.sql("DELETE FROM festival").update();
        redis.execute((RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
    }

    long contest(String title, String applyEnd, boolean hidden, String url) {
        jdbc.sql("INSERT INTO contest (title, host_name, apply_end_date, hidden_at) VALUES (?, '시험 주최', ?, ?)")
                .params(title, applyEnd, hidden ? LocalDateTime.now(clock) : null).update();
        long id = jdbc.sql("SELECT id FROM contest WHERE title = ?").param(title).query(Long.class).single();
        jdbc.sql("INSERT INTO contest_link (contest_id, url, kind, is_primary) VALUES (?, ?, 'OFFICIAL_APPLY', TRUE)")
                .params(id, url).update();
        return id;
    }

    long festival(String name, String start, String end, String url) {
        String sido = jdbc.sql("SELECT code FROM region WHERE parent_code IS NULL ORDER BY code LIMIT 1").query(String.class).single();
        jdbc.sql("INSERT INTO festival (name, sido_code, start_date, end_date, source) VALUES (?, ?, ?, ?, 'ADMIN')")
                .params(name, sido, start, end).update();
        long id = jdbc.sql("SELECT id FROM festival WHERE name = ?").param(name).query(Long.class).single();
        jdbc.sql("INSERT INTO festival_link (festival_id, url, kind, is_primary) VALUES (?, ?, 'OFFICIAL', TRUE)")
                .params(id, url).update();
        return id;
    }

    int failCount(String table, String url) {
        return jdbc.sql("SELECT fail_count FROM " + table + " WHERE url = ?").param(url).query(Integer.class).single();
    }

    @Test
    void failuresAddUpAndALivingLinkResetsThem() {
        contest("살아 있는 공모전", "2026-12-20", false, "https://alive.example.org/");
        contest("죽은 공모전", "2026-12-20", false, "https://dead.example.org/");
        festival("죽은 축제", "2026-12-24", "2026-12-25", "https://dead-festival.example.org/");
        given(probe.check("https://alive.example.org/")).willReturn(new Result(Outcome.OK, 200));
        given(probe.check("https://dead.example.org/")).willReturn(new Result(Outcome.HTTP_ERROR, 404));
        given(probe.check("https://dead-festival.example.org/")).willReturn(new Result(Outcome.UNREACHABLE, 0));

        LinkCheckService.Summary first = service.run();
        service.run();

        assertThat(first.checked()).isEqualTo(3);
        assertThat(first.failed()).isEqualTo(2);
        assertThat(failCount("contest_link", "https://alive.example.org/")).isZero();
        assertThat(failCount("contest_link", "https://dead.example.org/")).isEqualTo(2);
        assertThat(failCount("festival_link", "https://dead-festival.example.org/")).isEqualTo(2);
        assertThat(jdbc.sql("SELECT last_status FROM contest_link WHERE url = 'https://dead.example.org/'")
                .query(Integer.class).single()).isEqualTo(404);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest_link WHERE last_checked_at IS NULL")
                .query(Integer.class).single()).isZero();

        given(probe.check("https://dead.example.org/")).willReturn(new Result(Outcome.OK, 200));
        service.run();
        assertThat(failCount("contest_link", "https://dead.example.org/")).as("살아나면 0으로").isZero();
    }

    @Test
    void hiddenAndFinishedItemsAreNotRequested() {
        contest("숨긴 공모전", "2026-12-20", true, "https://hidden.example.org/");
        contest("마감 지난 공모전", "2026-12-12", false, "https://closed.example.org/");
        festival("끝난 축제", "2026-12-01", "2026-12-02", "https://ended.example.org/");
        festival("오늘 끝나는 축제", "2026-12-10", "2026-12-13", "https://today.example.org/");
        given(probe.check(anyString())).willReturn(new Result(Outcome.OK, 200));

        LinkCheckService.Summary summary = service.run();

        assertThat(summary.checked()).isEqualTo(1);
        verify(probe).check("https://today.example.org/");
        verify(probe, never()).check("https://hidden.example.org/");
        verify(probe, never()).check("https://closed.example.org/");
        verify(probe, never()).check("https://ended.example.org/");
    }

    @Test
    void oneBrokenProbeDoesNotStopTheRest() {
        contest("예외가 나는 공모전", "2026-12-20", false, "https://boom.example.org/");
        contest("그다음 공모전", "2026-12-21", false, "https://next.example.org/");
        given(probe.check("https://boom.example.org/")).willThrow(new IllegalStateException("boom"));
        given(probe.check("https://next.example.org/")).willReturn(new Result(Outcome.OK, 200));

        LinkCheckService.Summary summary = service.run();

        assertThat(summary.checked()).isEqualTo(2);
        assertThat(failCount("contest_link", "https://boom.example.org/")).isEqualTo(1);
        assertThat(jdbc.sql("SELECT last_checked_at FROM contest_link WHERE url = 'https://next.example.org/'")
                .query(LocalDateTime.class).single()).isNotNull();
    }

    @Test
    void theDeadLinkListIsForAdminsAndShowsOnlyFailingLinks() {
        long deadId = contest("죽은 공모전", "2026-12-20", false, "https://dead.example.org/");
        contest("살아 있는 공모전", "2026-12-20", false, "https://alive.example.org/");
        given(probe.check("https://dead.example.org/")).willReturn(new Result(Outcome.BLOCKED, 0));
        given(probe.check("https://alive.example.org/")).willReturn(new Result(Outcome.OK, 200));
        service.run();

        assertThat(mvc.get().uri("/api/v1/admin/link-checks").exchange()).hasStatus(401);

        AdminFixture admin = new AdminFixture(mvc, json, auth, clock);
        JsonNode list = admin.body(mvc.get().uri("/api/v1/admin/link-checks").header("Authorization", admin.bearer()).exchange());
        assertThat(list).hasSize(1);
        JsonNode row = list.get(0);
        assertThat(row.get("targetType").asString()).isEqualTo("CONTEST");
        assertThat(row.get("targetId").asLong()).isEqualTo(deadId);
        assertThat(row.get("title").asString()).isEqualTo("죽은 공모전");
        assertThat(row.get("url").asString()).isEqualTo("https://dead.example.org/");
        assertThat(row.get("failCount").asInt()).isEqualTo(1);
        assertThat(row.get("lastStatus").asInt()).isZero();
    }
}
