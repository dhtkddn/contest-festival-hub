package kr.yeollimpyo.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.util.Map;
import kr.yeollimpyo.admin.application.AdminAuthService;
import kr.yeollimpyo.support.AdminFixture;
import kr.yeollimpyo.support.CapturedMails;
import kr.yeollimpyo.support.CapturedMails.Mailbox;
import kr.yeollimpyo.support.IntegrationTestContainers;
import kr.yeollimpyo.support.MemberFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.ObjectMapper;

/**
 * 관리자 문지기(브리프 11절). 검토 초점: 직접 가입 불가, 비밀번호만으로는 못 들어감,
 * 회원 토큰으로 관리자 주소 403, 관리자 토큰으로 회원 주소 403, 한 번 쓴 번호 재사용 불가.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00"
})
@AutoConfigureMockMvc
@Import({IntegrationTestContainers.class, CapturedMails.class})
class AdminAuthIT {

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired Mailbox mailbox;
    @Autowired StringRedisTemplate redis;
    @Autowired AdminAuthService auth;
    @Autowired Clock clock;
    AdminFixture admin;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM admin_audit_log").update();
        jdbc.sql("DELETE FROM admin_user").update();
        jdbc.sql("DELETE FROM member").update();
        redis.execute((RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
        mailbox.clear();
        admin = new AdminFixture(mvc, json, auth, clock);
    }

    @Test
    void bothStepsAreNeededToReachAdminAddresses() {
        admin.create();
        assertThat(mvc.get().uri("/api/v1/admin/audit-logs").exchange()).hasStatus(401);

        String challenge = admin.challenge();
        assertThat(get("/api/v1/admin/audit-logs", "Bearer " + challenge)).as("비밀번호만 통과한 토큰").hasStatus(403);

        MvcTestResult done = admin.post("/api/v1/admin/auth/totp", Map.of("challengeToken", challenge, "code", admin.currentCode()));
        assertThat(done).hasStatusOk();
        String bearer = "Bearer " + admin.body(done).get("accessToken").asString();
        assertThat(admin.body(done).get("expiresInSeconds").asLong()).isEqualTo(1800);

        assertThat(get("/api/v1/admin/audit-logs", bearer)).hasStatusOk();
        assertThat(get("/api/v1/me", bearer)).as("관리자 토큰은 회원 주소에 못 쓴다").hasStatus(403);
    }

    @Test
    void wrongPasswordUnknownEmailAndWrongCodeAreRefusedAlike() {
        admin.create();
        MvcTestResult wrong = admin.post("/api/v1/admin/auth/login", Map.of("email", AdminFixture.EMAIL, "password", "wrong-password-123"));
        MvcTestResult unknown = admin.post("/api/v1/admin/auth/login", Map.of("email", "nobody@example.org", "password", AdminFixture.PASSWORD));
        assertThat(wrong).hasStatus(401);
        assertThat(unknown).hasStatus(401);
        assertThat(admin.body(wrong).get("detail").asString()).isEqualTo(admin.body(unknown).get("detail").asString());

        String challenge = admin.challenge();
        String code = admin.currentCode();
        String off = code.equals("000000") ? "000001" : "000000";
        assertThat(admin.post("/api/v1/admin/auth/totp", Map.of("challengeToken", challenge, "code", off))).hasStatus(401);
        assertThat(admin.post("/api/v1/admin/auth/totp", Map.of("challengeToken", "not-a-token", "code", code))).hasStatus(401);
    }

    @Test
    void aCodeWorksOnlyOnce() {
        admin.create();
        String code = admin.currentCode();
        assertThat(admin.post("/api/v1/admin/auth/totp", Map.of("challengeToken", admin.challenge(), "code", code))).hasStatusOk();
        assertThat(admin.post("/api/v1/admin/auth/totp", Map.of("challengeToken", admin.challenge(), "code", code)))
                .as("같은 번호를 다시").hasStatus(401);
    }

    @Test
    void repeatedWrongCodesAreRateLimited() {
        admin.create();
        String challenge = admin.challenge();
        String off = admin.currentCode().equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) {
            assertThat(admin.post("/api/v1/admin/auth/totp", Map.of("challengeToken", challenge, "code", off))).hasStatus(401);
        }
        assertThat(admin.post("/api/v1/admin/auth/totp", Map.of("challengeToken", challenge, "code", admin.currentCode())))
                .as("여섯 번째부터는 맞는 번호도 잠깐 막는다").hasStatus(429);
    }

    @Test
    void membersCannotReachAdminAddressesAndAdminsCannotSignUp() {
        MemberFixture members = new MemberFixture(mvc, json, mailbox);
        String member = members.verifiedMember("student@example.org").bearer();
        assertThat(get("/api/v1/admin/audit-logs", member)).hasStatus(403);
        assertThat(get("/api/v1/me", member)).hasStatusOk();

        // 회원 테이블의 role 값이 ADMIN이 되더라도, 회원 로그인으로 받은 토큰은 관리자 주소에 닿지 못한다
        jdbc.sql("UPDATE member SET role = 'ADMIN' WHERE email = 'student@example.org'").update();
        String forged = "Bearer " + admin.body(admin.post("/api/v1/auth/login",
                Map.of("email", "student@example.org", "password", MemberFixture.PASSWORD))).get("accessToken").asString();
        assertThat(get("/api/v1/admin/audit-logs", forged)).hasStatus(403);
        assertThat(get("/api/v1/admin/stats", forged)).hasStatus(403);
        jdbc.sql("UPDATE member SET role = 'USER' WHERE email = 'student@example.org'").update();

        // 회원으로 가입한 주소와 비밀번호로는 관리자 로그인이 되지 않는다(테이블이 다르다)
        assertThat(admin.post("/api/v1/admin/auth/login",
                Map.of("email", "student@example.org", "password", MemberFixture.PASSWORD))).hasStatus(401);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM admin_user").query(Long.class).single()).isZero();
    }

    @Test
    void creatingAnAdminNeedsALongPasswordAndDoesNotOverwriteSilently() {
        assertThatThrownBy(() -> auth.create("admin@example.org", "short", false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> auth.create("not-an-email", AdminFixture.PASSWORD, false)).isInstanceOf(IllegalArgumentException.class);
        auth.create("Admin@Example.org", AdminFixture.PASSWORD, false);
        assertThatThrownBy(() -> auth.create("admin@example.org", AdminFixture.PASSWORD, false))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("이미 있는");
        String stored = jdbc.sql("SELECT totp_secret_enc FROM admin_user").query(String.class).single();
        String again = auth.create("admin@example.org", AdminFixture.PASSWORD, true).totpSecretBase32();
        assertThat(stored).as("비밀 값은 평문으로 저장하지 않는다").doesNotContain(again);
        assertThat(jdbc.sql("SELECT totp_secret_enc FROM admin_user").query(String.class).single()).isNotEqualTo(stored);
    }

    MvcTestResult get(String uri, String bearer) {
        return mvc.get().uri(uri).header("Authorization", bearer).exchange();
    }
}
