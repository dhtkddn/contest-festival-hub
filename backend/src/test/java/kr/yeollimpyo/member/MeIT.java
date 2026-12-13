package kr.yeollimpyo.member;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import kr.yeollimpyo.support.CapturedMails;
import kr.yeollimpyo.support.CapturedMails.Mailbox;
import kr.yeollimpyo.support.IntegrationTestContainers;
import kr.yeollimpyo.support.MemberFixture;
import kr.yeollimpyo.support.MemberFixture.Login;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 내 정보와 탈퇴, 그리고 로그인이 필요한 주소의 문지기.
 * 검토 초점: 토큰 없이는 401, 공개 주소는 그대로, 탈퇴하면 개인 정보 행이 실제로 없어짐.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00"
})
@AutoConfigureMockMvc
@Import({IntegrationTestContainers.class, CapturedMails.class})
class MeIT {

    static final String EMAIL = "parent@example.org";

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired Mailbox mailbox;
    @Autowired StringRedisTemplate redis;
    MemberFixture members;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM member").update();
        redis.execute((RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
        mailbox.clear();
        members = new MemberFixture(mvc, json, mailbox);
    }

    @Test
    void protectedAddressesNeedATokenButPublicOnesDoNot() {
        MvcTestResult noToken = mvc.get().uri("/api/v1/me").exchange();
        assertThat(noToken).hasStatus(401).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(members.body(noToken).get("code").asString()).isEqualTo("UNAUTHORIZED");

        assertThat(mvc.get().uri("/api/v1/me").header("Authorization", "Bearer not-a-token").exchange()).hasStatus(401);
        assertThat(mvc.get().uri("/api/v1/me/bookmarks/ids").exchange()).hasStatus(401);
        assertThat(mvc.put().uri("/api/v1/me/bookmarks/contests/1").exchange()).hasStatus(401);
        assertThat(mvc.get().uri("/api/v1/me/calendar?month=2026-12").exchange()).hasStatus(401);

        assertThat(mvc.get().uri("/api/v1/contests").exchange()).hasStatusOk();
        assertThat(mvc.get().uri("/api/v1/festivals").exchange()).hasStatusOk();
        assertThat(mvc.get().uri("/api/v1/ping").exchange()).hasStatusOk();
        assertThat(mvc.get().uri("/actuator/health").exchange()).hasStatusOk();
    }

    @Test
    void meShowsMyOwnRowAndNeverThePasswordHash() throws Exception {
        Login login = members.verifiedMember(EMAIL);
        members.verifiedMember("other@example.org");

        MvcTestResult result = mvc.get().uri("/api/v1/me").header("Authorization", login.bearer()).exchange();

        assertThat(result).hasStatusOk();
        JsonNode me = members.body(result);
        assertThat(me.get("email").asString()).isEqualTo(EMAIL);
        assertThat(me.get("nickname").isNull()).isTrue();
        assertThat(me.get("schoolLevel").isNull()).isTrue();
        assertThat(me.get("interestCategoryIds").isEmpty()).isTrue();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("argon2").doesNotContain("password");
    }

    @Test
    void profileUpdateReplacesEverythingAndCanClearValues() {
        Login login = members.verifiedMember(EMAIL);
        jdbc.sql("INSERT IGNORE INTO category (name, sort_order) VALUES ('내 정보 시험 분야', 999)").update();
        long category = jdbc.sql("SELECT id FROM category WHERE name = '내 정보 시험 분야'").query(Long.class).single();

        JsonNode saved = members.body(put(login, Map.of("nickname", " 두리 엄마 ", "schoolLevel", "ELEMENTARY",
                "interestCategoryIds", List.of(category, category), "interestRegionCodes", List.of("11", "12"))));
        assertThat(saved.get("nickname").asString()).isEqualTo("두리 엄마");
        assertThat(saved.get("schoolLevel").asString()).isEqualTo("ELEMENTARY");
        assertThat(saved.get("interestCategoryIds").size()).isEqualTo(1);
        assertThat(saved.get("interestRegionCodes").size()).isEqualTo(2);

        java.util.HashMap<String, Object> cleared = new java.util.HashMap<>();
        cleared.put("nickname", null);
        cleared.put("schoolLevel", null);
        cleared.put("interestCategoryIds", List.of());
        cleared.put("interestRegionCodes", List.of());
        JsonNode after = members.body(put(login, cleared));
        assertThat(after.get("nickname").isNull()).isTrue();
        assertThat(after.get("schoolLevel").isNull()).isTrue();
        assertThat(after.get("interestRegionCodes").isEmpty()).isTrue();
    }

    @Test
    void profileUpdateRejectsUnknownCategoryRegionAndBadNickname() {
        Login login = members.verifiedMember(EMAIL);

        assertThat(put(login, Map.of("nickname", "두리", "interestCategoryIds", List.of(999_999L),
                "interestRegionCodes", List.of()))).hasStatus(400);
        assertThat(put(login, Map.of("nickname", "두리", "interestCategoryIds", List.of(),
                "interestRegionCodes", List.of("29")))).hasStatus(400); // 통합 전 광주 코드
        assertThat(put(login, Map.of("nickname", "두리", "interestCategoryIds", List.of(),
                "interestRegionCodes", List.of("11680")))).hasStatus(400); // 시군구는 받지 않는다
        assertThat(put(login, Map.of("nickname", "가", "interestCategoryIds", List.of(),
                "interestRegionCodes", List.of()))).hasStatus(400).bodyText().contains("2~12자");
    }

    @Test
    void withdrawalNeedsThePasswordAndDeletesEveryPersonalRow() {
        Login login = members.verifiedMember(EMAIL);
        long festival = insertFestival();
        assertThat(mvc.put().uri("/api/v1/me/bookmarks/festivals/" + festival).header("Authorization", login.bearer())
                .exchange()).hasStatus(204);
        put(login, Map.of("nickname", "두리", "interestCategoryIds", List.of(), "interestRegionCodes", List.of("11")));

        MvcTestResult wrong = delete(login, "wrong-password");
        assertThat(wrong).hasStatus(403);
        assertThat(members.body(wrong).get("code").asString()).isEqualTo("PASSWORD_MISMATCH");
        assertThat(count("member")).isEqualTo(1);

        assertThat(delete(login, MemberFixture.PASSWORD)).hasStatus(204);

        for (String table : List.of("member", "member_preference", "member_interest_region", "member_token", "bookmark")) {
            assertThat(count(table)).as(table).isZero();
        }
        assertThat(redis.keys("auth:*")).isEmpty();
        // 액세스 토큰은 15분까지 살아 있지만 회원이 없으므로 로그인 안 한 것으로 본다
        assertThat(mvc.get().uri("/api/v1/me").header("Authorization", login.bearer()).exchange()).hasStatus(401);
        assertThat(mvc.post().uri("/api/v1/auth/refresh").cookie(login.refreshCookie()).exchange()).hasStatus(401);
        assertThat(members.loginResult(EMAIL, MemberFixture.PASSWORD)).hasStatus(401);
        assertThat(count("festival")).isEqualTo(1); // 축제 자체는 그대로
        jdbc.sql("DELETE FROM festival WHERE id = ?").param(festival).update();
    }

    @Test
    void passwordGuessingThroughWithdrawalIsLimited() {
        Login login = members.verifiedMember(EMAIL);
        for (int i = 0; i < 5; i++) {
            assertThat(delete(login, "wrong-password")).hasStatus(403);
        }
        assertThat(delete(login, MemberFixture.PASSWORD)).hasStatus(429);
        assertThat(count("member")).isEqualTo(1);
    }

    private MvcTestResult put(Login login, Map<String, ?> body) {
        return mvc.put().uri("/api/v1/me").header("Authorization", login.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).exchange();
    }

    private MvcTestResult delete(Login login, String password) {
        return mvc.delete().uri("/api/v1/me").header("Authorization", login.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("password", password)))
                .exchange();
    }

    private long count(String table) {
        return jdbc.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
    }

    private long insertFestival() {
        var keys = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.sql("INSERT INTO festival (name, sido_code, start_date, source) VALUES ('탈퇴 시험 축제', '11', '2026-12-20', 'ADMIN')")
                .update(keys);
        return keys.getKey().longValue();
    }
}
