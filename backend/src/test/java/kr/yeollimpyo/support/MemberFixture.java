package kr.yeollimpyo.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.Map;
import kr.yeollimpyo.support.CapturedMails.Mail;
import kr.yeollimpyo.support.CapturedMails.Mailbox;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 회원 관련 통합 테스트가 함께 쓰는 동작: 요청 보내기, 메일 기다리기, 가입부터 로그인까지. */
public class MemberFixture {

    public static final String PASSWORD = "correct-horse-battery";

    public record Login(String accessToken, Cookie refreshCookie) {
        public String bearer() {
            return "Bearer " + accessToken;
        }
    }

    private final MockMvcTester mvc;
    private final ObjectMapper json;
    private final Mailbox mailbox;

    public MemberFixture(MockMvcTester mvc, ObjectMapper json, Mailbox mailbox) {
        this.mvc = mvc;
        this.json = json;
        this.mailbox = mailbox;
    }

    public MvcTestResult post(String uri, Map<String, ?> body) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).exchange();
    }

    public MvcTestResult signup(String email) {
        return post("/api/v1/auth/signup",
                Map.of("email", email, "password", PASSWORD, "over14", true, "agreedToTerms", true));
    }

    /** 메일은 따로 보내므로 올 때까지 기다린다. */
    public Mail lastMailTo(String email, int expectedCount) {
        await().atMost(Duration.ofSeconds(5)).until(() -> mailsTo(email) >= expectedCount);
        return mailbox.all().stream().filter(m -> m.to().equals(email)).reduce((a, b) -> b).orElseThrow();
    }

    public long mailsTo(String email) {
        return mailbox.all().stream().filter(m -> m.to().equals(email)).count();
    }

    public MvcTestResult loginResult(String email, String password) {
        return post("/api/v1/auth/login", Map.of("email", email, "password", password));
    }

    public Login login(String email, String password) {
        MvcTestResult result = loginResult(email, password);
        assertThat(result).hasStatusOk();
        return new Login(body(result).get("accessToken").asString(), result.getResponse().getCookie("refresh_token"));
    }

    /** 가입 → 메일의 토큰으로 인증 → 로그인. */
    public Login verifiedMember(String email) {
        assertThat(signup(email)).hasStatus(202);
        String token = lastMailTo(email, 1).token();
        assertThat(post("/api/v1/auth/email-verifications", Map.of("token", token))).hasStatus(204);
        return login(email, PASSWORD);
    }

    public JsonNode body(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }
}
