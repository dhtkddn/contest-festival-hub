package kr.yeollimpyo.contest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.admin.application.AdminAuthService;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 공모전 목록 캐시(ADR-0025). 검토 초점: 캐시가 실제로 쓰인다, 관리자가 등록·숨김 하면 바로 반영된다,
 * 캐시에서 꺼낸 응답이 처음 만든 응답과 같다, 조건이 다르면 섞이지 않는다.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00",
        "app.cache.contest-list.enabled=true"
})
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class ContestListCacheIT {

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired StringRedisTemplate redis;
    @Autowired AdminAuthService auth;
    @Autowired Clock clock;
    AdminFixture admin;
    String bearer;
    long categoryId;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM admin_audit_log").update();
        jdbc.sql("DELETE FROM admin_user").update();
        jdbc.sql("DELETE FROM contest").update();
        jdbc.sql("DELETE FROM category WHERE parent_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM category").update();
        jdbc.sql("INSERT INTO category (parent_id, code, name, sort_order) VALUES (NULL, 'T1', '시험 대분류', 1)").update();
        long parent = jdbc.sql("SELECT id FROM category WHERE code = 'T1'").query(Long.class).single();
        jdbc.sql("INSERT INTO category (parent_id, code, name, sort_order) VALUES (?, 'T101', '시험 소분류', 1)").param(parent).update();
        categoryId = jdbc.sql("SELECT id FROM category WHERE code = 'T101'").query(Long.class).single();
        redis.execute((RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
        admin = new AdminFixture(mvc, json, auth, clock);
        bearer = admin.bearer(); // 한 번만 로그인한다(같은 인증 숫자는 다시 쓸 수 없다)
    }

    JsonNode list(String query) {
        return admin.body(mvc.get().uri("/api/v1/contests" + query).exchange());
    }

    void insertDirectly(String title) {
        jdbc.sql("""
                INSERT INTO contest (title, host_name, apply_end_date, first_come, affiliation_restricted, is_sample,
                    created_at, updated_at, created_by, updated_by)
                VALUES (?, '시험 주최', '2026-12-25', FALSE, FALSE, FALSE, NOW(6), NOW(6), 'test', 'test')""")
                .param(title).update();
    }

    long registerAsAdmin(String title) {
        Map<String, Object> body = Map.ofEntries(
                Map.entry("title", title), Map.entry("hostName", "시험 주최"), Map.entry("applyEndDate", "2026-12-20"),
                Map.entry("firstCome", false), Map.entry("categoryIds", List.of(categoryId)),
                Map.entry("targets", List.of("HIGH")), Map.entry("participation", List.of("INDIVIDUAL")),
                Map.entry("hostTypes", List.of("PUBLIC")), Map.entry("regionCodes", List.of()),
                Map.entry("affiliationRestricted", false), Map.entry("links", List.of()), Map.entry("schedules", List.of()));
        var result = mvc.post().uri("/api/v1/admin/contests").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).exchange();
        assertThat(result).hasStatus(201);
        return admin.body(result).get("id").asLong();
    }

    @Test
    void theFirstPageIsServedFromTheCacheUntilAnAdminChangesSomething() {
        insertDirectly("처음부터 있던 공모전");
        JsonNode first = list("");
        assertThat(first.get("totalCount").asLong()).isEqualTo(1);

        insertDirectly("DB에 몰래 넣은 공모전"); // 관리자 화면을 거치지 않았으므로 캐시는 모른다
        JsonNode cached = list("");
        assertThat(cached).as("캐시에서 꺼낸 응답은 처음 응답과 글자까지 같다").isEqualTo(first);

        long id = registerAsAdmin("관리자가 넣은 공모전");
        JsonNode afterCreate = list("");
        assertThat(afterCreate.get("totalCount").asLong()).as("관리자가 등록하면 바로 보인다").isEqualTo(3);

        assertThat(mvc.post().uri("/api/v1/admin/contests/" + id + "/hide").header("Authorization", bearer).exchange())
                .hasStatus(204);
        JsonNode afterHide = list("");
        assertThat(afterHide.get("totalCount").asLong()).as("숨기면 바로 사라진다").isEqualTo(2);
        assertThat(afterHide.get("items").valueStream().map(n -> n.get("title").asString()).toList())
                .doesNotContain("관리자가 넣은 공모전");
    }

    @Test
    void differentFiltersAndSortsDoNotShareAnEntry() {
        registerAsAdmin("고등학생 공모전");
        assertThat(list("?level=HIGH").get("totalCount").asLong()).isEqualTo(1);
        assertThat(list("?level=ELEMENTARY").get("totalCount").asLong()).isZero();
        assertThat(list("?level=HIGH&sort=latest").get("items")).hasSize(1);
        assertThat(list("?level=HIGH&size=1").get("items")).hasSize(1);
        assertThat(list("?q=없는말").get("totalCount").asLong()).isZero();
    }

    @Test
    void laterPagesReuseTheCachedCountButReadTheirOwnRows() {
        for (int i = 0; i < 3; i++) registerAsAdmin("공모전 " + i);
        JsonNode first = list("?size=2");
        JsonNode second = list("?size=2&cursor=" + first.get("nextCursor").asString());

        assertThat(second.get("items")).hasSize(1);
        assertThat(second.get("totalCount").asLong()).isEqualTo(3);
        assertThat(second.get("nextCursor").isNull()).isTrue();
    }
}
