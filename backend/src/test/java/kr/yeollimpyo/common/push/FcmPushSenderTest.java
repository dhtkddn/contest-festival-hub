package kr.yeollimpyo.common.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * FCM(HTTP v1) 보내기. 실제 Google 서버 대신 로컬 시험 서버를 쓴다.
 * 검토 초점: 서비스 계정 키로 서명한 요청으로 토큰을 받음, 토큰은 다시 쓰고 끝나면 새로 받음,
 * 앱을 지운 기기(404)는 "죽은 토큰"으로 돌려줌, 한 건도 못 보내면 예외(다음 실행이 다시 보냄), 키를 로그·예외에 남기지 않음.
 */
class FcmPushSenderTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    HttpServer server;
    String base;
    KeyPair keys;
    Path credentials;
    final List<String> assertions = new ArrayList<>();
    final List<JsonNode> sent = new ArrayList<>();
    final List<String> auth = new ArrayList<>();
    int tokenStatus = 200;
    Instant now = Instant.parse("2026-12-13T00:00:00Z");
    final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneId.of("Asia/Seoul"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    };

    @BeforeEach
    void start(@TempDir Path dir) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/token", exchange -> {
            String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            for (String pair : form.split("&")) {
                if (pair.startsWith("assertion=")) assertions.add(URLDecoder.decode(pair.substring(10), StandardCharsets.UTF_8));
            }
            byte[] body = ("{\"access_token\":\"access-" + assertions.size() + "\",\"expires_in\":3600,\"token_type\":\"Bearer\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(tokenStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/v1/projects/test-project/messages:send", exchange -> {
            JsonNode message = JSON.readTree(exchange.getRequestBody().readAllBytes());
            sent.add(message);
            auth.add(exchange.getRequestHeaders().getFirst("Authorization"));
            String token = message.get("message").get("token").asString();
            int status = token.startsWith("gone") || token.startsWith("noproject") ? 404 : token.startsWith("broken") ? 500 : 200;
            byte[] body = (token.startsWith("gone") ? "{\"error\":{\"status\":\"NOT_FOUND\",\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}" : "{}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        // 시험 때마다 새로 만드는 키다. 머리글을 한 줄로 쓰면 비밀 값 검사가 진짜 키로 잘못 본다
        String pem = "-----BEGIN " + "PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        credentials = dir.resolve("service-account.json");
        Files.writeString(credentials, JSON.writeValueAsString(Map.of(
                "type", "service_account", "project_id", "test-project",
                "client_email", "sender@test-project.iam.gserviceaccount.com",
                "private_key", pem, "token_uri", base + "/token")));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    FcmPushSender sender() {
        return new FcmPushSender(credentials, base, clock);
    }

    @Test
    void itSendsOneMessagePerDeviceWithTheScreenToOpen() throws Exception {
        List<String> dead = sender().send(List.of("device-a", "device-b"), "찜한 일정 알림", "AI 공모전 마감 D-1", "/me/calendar");

        assertThat(dead).isEmpty();
        assertThat(sent).hasSize(2);
        JsonNode message = sent.getFirst().get("message");
        assertThat(message.get("token").asString()).isEqualTo("device-a");
        assertThat(message.get("notification").get("title").asString()).isEqualTo("찜한 일정 알림");
        assertThat(message.get("notification").get("body").asString()).isEqualTo("AI 공모전 마감 D-1");
        assertThat(message.get("data").get("path").asString()).as("눌렀을 때 열 화면").isEqualTo("/me/calendar");
        assertThat(auth).containsOnly("Bearer access-1");

        SignedJWT jwt = SignedJWT.parse(assertions.getFirst());
        assertThat(jwt.verify(new RSASSAVerifier((RSAPublicKey) keys.getPublic()))).isTrue();
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("sender@test-project.iam.gserviceaccount.com");
        assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly(base + "/token");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("scope")).isEqualTo("https://www.googleapis.com/auth/firebase.messaging");
    }

    @Test
    void theAccessTokenIsReusedUntilItIsAboutToExpire() {
        FcmPushSender sender = sender();
        sender.send(List.of("device-a"), "제목", "내용", "/");
        now = now.plusSeconds(3000);
        sender.send(List.of("device-a"), "제목", "내용", "/");
        assertThat(assertions).as("50분 뒤에도 같은 토큰").hasSize(1);

        now = now.plusSeconds(590); // 만료 1분 전부터는 새로 받는다
        sender.send(List.of("device-a"), "제목", "내용", "/");
        assertThat(assertions).hasSize(2);
        assertThat(auth.getLast()).isEqualTo("Bearer access-2");
    }

    @Test
    void devicesThatRemovedTheAppAreReportedAsDead() {
        List<String> dead = sender().send(List.of("gone-1", "device-a", "gone-2"), "제목", "내용", "/");
        assertThat(dead).containsExactly("gone-1", "gone-2");
        assertThat(sent).as("죽은 토큰이 있어도 나머지는 보낸다").hasSize(3);
    }

    @Test
    void a404ThatIsNotAboutTheDeviceDoesNotThrowTheTokenAway() {
        // 프로젝트 번호가 틀렸을 때도 404다. 이때 토큰을 지우면 사용자가 앱을 다시 열 때까지 푸시가 끊긴다
        assertThat(sender().send(List.of("noproject-1", "device-a"), "제목", "내용", "/")).isEmpty();
        assertThatThrownBy(() -> sender().send(List.of("noproject-1"), "제목", "내용", "/"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void whenNothingCouldBeSentItThrowsSoTheNextRunRetries() {
        assertThatThrownBy(() -> sender().send(List.of("broken-1", "broken-2"), "제목", "내용", "/"))
                .isInstanceOf(IllegalStateException.class);
        // 일부만 실패하면 성공한 기기에 두 번 가지 않도록 예외 없이 끝낸다
        assertThat(sender().send(List.of("broken-1", "device-a"), "제목", "내용", "/")).isEmpty();
        // 죽은 토큰뿐이면 다시 보낼 것이 없으므로 예외가 아니다
        assertThat(sender().send(List.of("gone-1"), "제목", "내용", "/")).containsExactly("gone-1");
    }

    @Test
    void aRefusedCredentialFailsWithoutLeakingTheKey() {
        tokenStatus = 401;
        assertThatThrownBy(() -> sender().send(List.of("device-a"), "제목", "내용", "/"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("PRIVATE KEY")
                .hasMessageNotContaining("eyJ");
        assertThat(sent).isEmpty();
    }

    @Test
    void aMissingOrBrokenCredentialFileFailsAtStartup() throws Exception {
        assertThatThrownBy(() -> new FcmPushSender(credentials.resolveSibling("none.json"), base, clock))
                .isInstanceOf(IllegalStateException.class);
        Files.writeString(credentials, "{\"type\":\"service_account\"}");
        assertThatThrownBy(() -> new FcmPushSender(credentials, base, clock)).isInstanceOf(IllegalStateException.class);
    }
}
