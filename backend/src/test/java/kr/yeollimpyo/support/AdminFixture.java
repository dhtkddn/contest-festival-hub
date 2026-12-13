package kr.yeollimpyo.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.Map;
import kr.yeollimpyo.admin.application.AdminAuthService;
import kr.yeollimpyo.admin.application.Totp;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 관리자 통합 테스트가 함께 쓰는 동작: 관리자 만들기, 두 단계 로그인. */
public class AdminFixture {

    public static final String EMAIL = "admin@example.org";
    public static final String PASSWORD = "admin-correct-horse";

    private final MockMvcTester mvc;
    private final ObjectMapper json;
    private final AdminAuthService auth;
    private final Clock clock;
    private byte[] secret;

    public AdminFixture(MockMvcTester mvc, ObjectMapper json, AdminAuthService auth, Clock clock) {
        this.mvc = mvc;
        this.json = json;
        this.auth = auth;
        this.clock = clock;
    }

    public void create() {
        secret = decodeBase32(auth.create(EMAIL, PASSWORD, true).totpSecretBase32());
    }

    public String currentCode() {
        return Totp.code(secret, Totp.step(clock.instant().getEpochSecond()));
    }

    public MvcTestResult post(String uri, Map<String, ?> body) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).exchange();
    }

    public String challenge() {
        MvcTestResult result = post("/api/v1/admin/auth/login", Map.of("email", EMAIL, "password", PASSWORD));
        assertThat(result).hasStatusOk();
        return body(result).get("challengeToken").asString();
    }

    /** 관리자를 만들고 두 단계를 거쳐 "Bearer ..." 값을 돌려준다. */
    public String bearer() {
        create();
        MvcTestResult result = post("/api/v1/admin/auth/totp", Map.of("challengeToken", challenge(), "code", currentCode()));
        assertThat(result).hasStatusOk();
        return "Bearer " + body(result).get("accessToken").asString();
    }

    public JsonNode body(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private static byte[] decodeBase32(String text) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char c : text.toCharArray()) {
            buffer = (buffer << 5) | alphabet.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                out.write((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return out.toByteArray();
    }
}
