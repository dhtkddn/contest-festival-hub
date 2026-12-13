package kr.yeollimpyo.member;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import java.util.Map;
import kr.yeollimpyo.support.CapturedMails;
import kr.yeollimpyo.support.CapturedMails.Mail;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.ObjectMapper;

/**
 * 가입, 이메일 인증, 로그인, 토큰 재발급, 비밀번호 재설정(ADR-0020).
 * 검토 초점: 가입 여부를 드러내지 않음, 한 번 쓴·만료된 토큰 거절, 리프레시 토큰 재사용 감지, 횟수 제한.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00",
        "app.auth.cookie-secure=true"
})
@AutoConfigureMockMvc
@Import({IntegrationTestContainers.class, CapturedMails.class})
class AuthIT {

    static final String EMAIL = "student@example.org";

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired Mailbox mailbox;
    @Autowired StringRedisTemplate redis;
    MemberFixture members;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM member").update();
        redis.execute((org.springframework.data.redis.core.RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
        mailbox.clear();
        members = new MemberFixture(mvc, json, mailbox);
    }

    // ---- 가입과 이메일 인증 ----

    @Test
    void signupSendsVerificationMailAndStoresOnlyHashes() {
        assertThat(members.signup("Student@Example.org")).hasStatus(202);

        Mail mail = members.lastMailTo(EMAIL, 1);
        assertThat(mail.subject()).contains("열림표").contains("이메일 주소를 확인");
        assertThat(mail.text()).contains("http://localhost:5173/verify-email?token=");

        var row = jdbc.sql("SELECT email, password_hash, email_verified_at FROM member").query().singleRow();
        assertThat(row.get("email")).isEqualTo(EMAIL); // 소문자로 저장
        assertThat((String) row.get("password_hash")).startsWith("$argon2id$").doesNotContain(MemberFixture.PASSWORD);
        assertThat(row.get("email_verified_at")).isNull();
        String storedHash = jdbc.sql("SELECT token_hash FROM member_token").query(String.class).single();
        assertThat(storedHash).hasSize(64).isNotEqualTo(mail.token()); // 원문 토큰은 DB에 없다
    }

    @Test
    void signupRejectsUnder14MissingConsentAndWeakInput() {
        assertThat(members.post("/api/v1/auth/signup", Map.of("email", EMAIL, "password", MemberFixture.PASSWORD,
                "over14", false, "agreedToTerms", true))).hasStatus(400).bodyText().contains("만 14세 이상");
        assertThat(members.post("/api/v1/auth/signup", Map.of("email", EMAIL, "password", MemberFixture.PASSWORD,
                "over14", true, "agreedToTerms", false))).hasStatus(400);
        assertThat(members.post("/api/v1/auth/signup", Map.of("email", EMAIL, "password", "short",
                "over14", true, "agreedToTerms", true))).hasStatus(400).bodyText().contains("8~64자");
        assertThat(members.post("/api/v1/auth/signup", Map.of("email", "not-an-email", "password", MemberFixture.PASSWORD,
                "over14", true, "agreedToTerms", true))).hasStatus(400);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM member").query(Long.class).single()).isZero();
    }

    @Test
    void signupWithRegisteredEmailLooksTheSameAndOnlySendsNotice() {
        members.verifiedMember(EMAIL);

        MvcTestResult again = members.signup(EMAIL);

        assertThat(again).hasStatus(202);
        assertThat(again.getResponse().getContentAsByteArray()).isEmpty();
        Mail notice = members.lastMailTo(EMAIL, 2);
        assertThat(notice.subject()).contains("이미 가입된");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM member").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void secondSignupBeforeVerificationReplacesThePasswordSoNobodyCanPreClaimAnAccount() {
        // 남이 먼저 내 주소로 가입해 두었다(인증은 못 한다)
        members.post("/api/v1/auth/signup", Map.of("email", EMAIL, "password", "attacker-chosen-password",
                "over14", true, "agreedToTerms", true));
        String stale = members.lastMailTo(EMAIL, 1).token();

        // 주소의 주인이 자기 비밀번호로 가입하고 새 메일의 주소로 인증한다
        assertThat(members.signup(EMAIL)).hasStatus(202);
        String fresh = members.lastMailTo(EMAIL, 2).token();
        assertThat(members.post("/api/v1/auth/email-verifications", Map.of("token", fresh))).hasStatus(204);
        // 인증이 끝나면 앞서 나간 메일의 주소는 모두 못 쓴다
        assertThat(members.post("/api/v1/auth/email-verifications", Map.of("token", stale))).hasStatus(400);

        assertThat(members.loginResult(EMAIL, "attacker-chosen-password")).hasStatus(401);
        assertThat(members.loginResult(EMAIL, MemberFixture.PASSWORD)).hasStatusOk();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM member").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void loginBeforeVerificationIsRefusedAndVerificationTokenWorksOnce() {
        members.signup(EMAIL);
        String token = members.lastMailTo(EMAIL, 1).token();

        MvcTestResult early = members.loginResult(EMAIL, MemberFixture.PASSWORD);
        assertThat(early).hasStatus(403);
        assertThat(members.body(early).get("code").asString()).isEqualTo("EMAIL_NOT_VERIFIED");

        assertThat(members.post("/api/v1/auth/email-verifications", Map.of("token", token))).hasStatus(204);
        MvcTestResult second = members.post("/api/v1/auth/email-verifications", Map.of("token", token));
        assertThat(second).hasStatus(400);
        assertThat(members.body(second).get("code").asString()).isEqualTo("TOKEN_INVALID");
        assertThat(members.loginResult(EMAIL, MemberFixture.PASSWORD)).hasStatusOk();
    }

    @Test
    void expiredOrUnknownVerificationTokenIsRejected() {
        members.signup(EMAIL);
        String token = members.lastMailTo(EMAIL, 1).token();
        jdbc.sql("UPDATE member_token SET expires_at = '2026-12-13 08:59:59'").update(); // 기준 시각 1초 전

        assertThat(members.post("/api/v1/auth/email-verifications", Map.of("token", token))).hasStatus(400);
        assertThat(members.post("/api/v1/auth/email-verifications", Map.of("token", "nope"))).hasStatus(400);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM member WHERE email_verified_at IS NOT NULL").query(Long.class).single()).isZero();
    }

    @Test
    void resentMailKeepsTheSignupPasswordAndOlderLinksDieOnceVerified() {
        members.signup(EMAIL);
        String first = members.lastMailTo(EMAIL, 1).token();

        assertThat(members.post("/api/v1/auth/email-verifications/resend", Map.of("email", EMAIL))).hasStatus(202);
        String second = members.lastMailTo(EMAIL, 2).token();
        assertThat(members.post("/api/v1/auth/email-verifications/resend", Map.of("email", "nobody@example.org")))
                .hasStatus(202);

        assertThat(members.post("/api/v1/auth/email-verifications", Map.of("token", second))).hasStatus(204);
        assertThat(members.post("/api/v1/auth/email-verifications", Map.of("token", first))).hasStatus(400);
        assertThat(members.loginResult(EMAIL, MemberFixture.PASSWORD)).hasStatusOk();
        assertThat(members.mailsTo("nobody@example.org")).isZero();
    }

    // ---- 로그인과 세션 ----

    @Test
    void loginReturnsAccessTokenInBodyAndRefreshTokenOnlyInHardenedCookie() throws Exception {
        members.signup(EMAIL);
        members.post("/api/v1/auth/email-verifications", Map.of("token", members.lastMailTo(EMAIL, 1).token()));

        MvcTestResult result = members.loginResult(EMAIL, MemberFixture.PASSWORD);

        assertThat(result).hasStatusOk();
        assertThat(members.body(result).get("expiresInSeconds").asInt()).isEqualTo(900);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("refresh");
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).contains("refresh_token=").contains("HttpOnly").contains("Secure")
                .contains("SameSite=Strict").contains("Path=/api/v1/auth");
        // 웹이 읽는 표시 쿠키에는 비밀이 없고 스크립트가 읽을 수 있어야 한다
        String hint = result.getResponse().getHeaders("Set-Cookie").get(1);
        assertThat(hint).startsWith("session_hint=1;").contains("Path=/;").doesNotContain("HttpOnly");
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameAnswer() throws Exception {
        members.verifiedMember(EMAIL);

        MvcTestResult wrong = members.loginResult(EMAIL, "wrong-password");
        MvcTestResult unknown = members.loginResult("nobody@example.org", "wrong-password");

        assertThat(wrong).hasStatus(401);
        assertThat(unknown).hasStatus(401);
        assertThat(wrong.getResponse().getContentAsString()).isEqualTo(unknown.getResponse().getContentAsString());
    }

    @Test
    void refreshRotatesTokenAndReuseOfOldTokenLogsOutEverySession() throws Exception {
        Login first = members.verifiedMember(EMAIL);
        Login otherDevice = members.login(EMAIL, MemberFixture.PASSWORD);

        MvcTestResult rotated = refresh(first.refreshCookie());
        assertThat(rotated).hasStatusOk();
        Cookie second = rotated.getResponse().getCookie("refresh_token");
        assertThat(second.getValue()).isNotEqualTo(first.refreshCookie().getValue());

        // 처음 쓴 직후의 재사용은 탭 동시 요청으로 보고 거절만 한다
        assertThat(refresh(first.refreshCookie())).hasStatus(401);
        assertThat(refresh(second)).hasStatusOk();

        // 시간이 지난 뒤의 재사용은 훔친 토큰으로 보고 전부 끊는다
        redis.keys("auth:rt:*").forEach(k -> {
            String v = redis.opsForValue().get(k);
            if (v != null && v.contains(":U:")) redis.opsForValue().set(k, v.substring(0, v.lastIndexOf(':') + 1) + "1");
        });
        assertThat(refresh(first.refreshCookie())).hasStatus(401);
        assertThat(refresh(otherDevice.refreshCookie())).hasStatus(401);
        assertThat(redis.keys("auth:rt:*")).isEmpty();
    }

    @Test
    void refreshWithoutCookieOrWithGarbageIsUnauthorized() {
        assertThat(mvc.post().uri("/api/v1/auth/refresh").exchange()).hasStatus(401);
        assertThat(refresh(new Cookie("refresh_token", "garbage"))).hasStatus(401);
    }

    @Test
    void logoutRevokesTheRefreshTokenAndClearsTheCookie() {
        Login login = members.verifiedMember(EMAIL);

        MvcTestResult out = mvc.post().uri("/api/v1/auth/logout").cookie(login.refreshCookie()).exchange();

        assertThat(out).hasStatus(204);
        assertThat(out.getResponse().getHeader("Set-Cookie")).contains("refresh_token=;").contains("Max-Age=0");
        assertThat(out.getResponse().getHeaders("Set-Cookie").get(1)).contains("session_hint=;").contains("Max-Age=0");
        assertThat(refresh(login.refreshCookie())).hasStatus(401);
    }

    @Test
    void tooManyLoginAttemptsAreLimitedWithRetryAfter() {
        members.verifiedMember(EMAIL);
        for (int i = 0; i < 9; i++) { // verifiedMember가 이미 한 번 로그인했다
            assertThat(members.loginResult(EMAIL, "wrong-password")).hasStatus(401);
        }

        MvcTestResult limited = members.loginResult(EMAIL, MemberFixture.PASSWORD);

        assertThat(limited).hasStatus(429);
        assertThat(Integer.parseInt(limited.getResponse().getHeader("Retry-After"))).isBetween(1, 600);
    }

    @Test
    void loginAttemptsOnOneAccountAreLimitedEvenFromManyAddresses() {
        members.verifiedMember(EMAIL);
        for (int i = 0; i < 19; i++) { // 주소를 바꿔 가며 한 계정을 두드린다
            String ip = "203.0.113." + i;
            assertThat(mvc.post().uri("/api/v1/auth/login").with(r -> { r.setRemoteAddr(ip); return r; })
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("email", EMAIL, "password", "wrong-password"))).exchange())
                    .hasStatus(401);
        }
        assertThat(members.loginResult(EMAIL, MemberFixture.PASSWORD)).hasStatus(429);
    }

    @Test
    void repeatedSignupsCannotFloodOneInbox() {
        for (int i = 0; i < 3; i++) {
            assertThat(members.signup(EMAIL)).hasStatus(202);
        }
        assertThat(members.signup(EMAIL)).hasStatus(429);
        assertThat(members.mailsTo(EMAIL)).isLessThanOrEqualTo(3);
    }

    // ---- 비밀번호 재설정 ----

    @Test
    void passwordResetChangesPasswordOnceAndLogsOutEverySession() {
        Login login = members.verifiedMember(EMAIL);

        assertThat(members.post("/api/v1/auth/password-resets", Map.of("email", EMAIL))).hasStatus(202);
        Mail mail = members.lastMailTo(EMAIL, 2);
        assertThat(mail.text()).contains("/password-reset/confirm?token=");
        Map<String, String> confirm = Map.of("token", mail.token(), "newPassword", "another-good-password");
        assertThat(members.post("/api/v1/auth/password-resets/confirm", confirm)).hasStatus(204);

        assertThat(members.post("/api/v1/auth/password-resets/confirm", confirm)).hasStatus(400); // 한 번만
        assertThat(refresh(login.refreshCookie())).hasStatus(401);
        assertThat(members.loginResult(EMAIL, MemberFixture.PASSWORD)).hasStatus(401);
        assertThat(members.loginResult(EMAIL, "another-good-password")).hasStatusOk();
    }

    @Test
    void passwordResetForUnknownEmailLooksTheSameAndSendsNothing() {
        MvcTestResult unknown = members.post("/api/v1/auth/password-resets", Map.of("email", "nobody@example.org"));

        assertThat(unknown).hasStatus(202);
        assertThat(unknown.getResponse().getContentAsByteArray()).isEmpty();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM member_token").query(Long.class).single()).isZero();
    }

    @Test
    void expiredResetTokenAndShortPasswordAreRejected() {
        members.verifiedMember(EMAIL);
        members.post("/api/v1/auth/password-resets", Map.of("email", EMAIL));
        String token = members.lastMailTo(EMAIL, 2).token();

        assertThat(members.post("/api/v1/auth/password-resets/confirm", Map.of("token", token, "newPassword", "short")))
                .hasStatus(400);
        jdbc.sql("UPDATE member_token SET expires_at = '2026-12-13 08:59:59' WHERE purpose = 'PASSWORD_RESET'").update();
        assertThat(members.post("/api/v1/auth/password-resets/confirm",
                Map.of("token", token, "newPassword", "another-good-password"))).hasStatus(400);
        assertThat(members.loginResult(EMAIL, MemberFixture.PASSWORD)).hasStatusOk();
    }

    @Test
    void resetRequestsPerEmailAreLimited() {
        members.verifiedMember(EMAIL);
        for (int i = 0; i < 3; i++) {
            assertThat(members.post("/api/v1/auth/password-resets", Map.of("email", EMAIL))).hasStatus(202);
        }
        assertThat(members.post("/api/v1/auth/password-resets", Map.of("email", EMAIL))).hasStatus(429);
    }

    private MvcTestResult refresh(Cookie cookie) {
        return mvc.post().uri("/api/v1/auth/refresh").cookie(cookie).exchange();
    }
}
