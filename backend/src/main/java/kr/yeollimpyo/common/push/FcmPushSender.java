package kr.yeollimpyo.common.push;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Firebase Cloud Messaging(HTTP v1)으로 앱 푸시를 보낸다(ADR-0023).
 * 서비스 계정 키 파일로 서명한 요청을 Google에 보내 한 시간짜리 접근 토큰을 받고, 기기마다 한 번씩 보낸다.
 * 키 파일은 서버에만 두고(FCM_CREDENTIALS_FILE), 내용은 로그와 예외에 남기지 않는다.
 */
public class FcmPushSender implements PushPort {

    public static final String DEFAULT_BASE_URL = "https://fcm.googleapis.com";
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final Duration TOKEN_MARGIN = Duration.ofSeconds(60);
    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final String projectId;
    private final String clientEmail;
    private final String tokenUri;
    private final PrivateKey privateKey;
    private final String baseUrl;
    private final Clock clock;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private String accessToken;
    private Instant accessTokenExpiresAt = Instant.MIN;

    public FcmPushSender(Path credentialsFile, String baseUrl, Clock clock) {
        this.baseUrl = baseUrl;
        this.clock = clock;
        try {
            JsonNode json = JSON.readTree(Files.readAllBytes(credentialsFile));
            this.projectId = required(json, "project_id");
            this.clientEmail = required(json, "client_email");
            this.tokenUri = required(json, "token_uri");
            this.privateKey = parseKey(required(json, "private_key"));
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            // 원인 예외를 붙이지 않는다(파일 내용이 메시지에 섞여 나올 수 있다)
            throw new IllegalStateException("FCM 서비스 계정 키 파일을 읽지 못했습니다: " + credentialsFile.getFileName()
                    + " (" + e.getClass().getSimpleName() + ")");
        }
    }

    @Override
    public boolean configured() {
        return true;
    }

    @Override
    public List<String> send(List<String> tokens, String title, String body, String link) {
        String bearer = accessToken();
        List<String> dead = new ArrayList<>();
        int delivered = 0;
        int failed = 0;
        for (String token : tokens) {
            HttpResponse<String> response = sendOne(bearer, token, title, body, link);
            int status = response == null ? 0 : response.statusCode();
            if (status == 200) {
                delivered++;
            } else if (status == 404 && unregistered(response.body())) {
                dead.add(token); // 앱을 지웠거나 토큰이 바뀌었다
            } else {
                // 프로젝트가 틀렸을 때도 404다. 그때 토큰을 지우면 안 되므로 실패로만 센다
                failed++;
                if (status == 401) forgetAccessToken();
                log.warn("FCM 보내기 실패: 상태 {}", status); // 기기 토큰과 응답 내용은 로그에 남기지 않는다
            }
        }
        if (delivered == 0 && failed > 0) {
            throw new IllegalStateException("푸시를 한 건도 보내지 못했습니다(" + failed + "건 실패).");
        }
        return dead;
    }

    /** 응답이 "이 기기 토큰은 더는 없다"(UNREGISTERED)인지. 읽을 수 없으면 아니라고 본다. */
    private static boolean unregistered(String body) {
        try {
            for (JsonNode detail : JSON.readTree(body).path("error").path("details")) {
                if ("UNREGISTERED".equals(detail.path("errorCode").asString(""))) return true;
            }
        } catch (RuntimeException e) {
            // 아래에서 false
        }
        return false;
    }

    private synchronized void forgetAccessToken() {
        accessToken = null;
    }

    /** @return 응답. 연결하지 못했으면 null */
    private @Nullable HttpResponse<String> sendOne(String bearer, String token, String title, String body, String link) {
        Map<String, Object> message = Map.of("message", Map.of(
                "token", token,
                "notification", Map.of("title", title, "body", body),
                "data", Map.of("path", link)));
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/projects/" + projectId + "/messages:send"))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + bearer)
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(message), StandardCharsets.UTF_8))
                .build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private synchronized String accessToken() {
        Instant now = clock.instant();
        if (accessToken != null && now.isBefore(accessTokenExpiresAt.minus(TOKEN_MARGIN))) {
            return accessToken;
        }
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                + "&assertion=" + URLEncoder.encode(assertion(now), StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(tokenUri))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("FCM 접근 토큰을 받지 못했습니다(상태 " + response.statusCode() + ").");
            }
            JsonNode json = JSON.readTree(response.body());
            accessToken = required(json, "access_token");
            accessTokenExpiresAt = now.plusSeconds(json.path("expires_in").asLong(3600));
            return accessToken;
        } catch (IOException e) {
            throw new IllegalStateException("FCM 접근 토큰 요청이 실패했습니다(" + e.getClass().getSimpleName() + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("FCM 접근 토큰 요청이 중단됐습니다.");
        }
    }

    /** 서비스 계정 키로 서명한 한 시간짜리 요청서(JWT). Google이 이것을 확인하고 접근 토큰을 준다. */
    private String assertion(Instant now) {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(clientEmail)
                .audience(tokenUri)
                .claim("scope", SCOPE)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        try {
            jwt.sign(new RSASSASigner(privateKey));
        } catch (JOSEException e) {
            throw new IllegalStateException("FCM 요청서에 서명하지 못했습니다.");
        }
        return jwt.serialize();
    }

    private static String required(JsonNode json, String field) {
        String value = json.path(field).asString(null);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("없는 항목: " + field);
        return value;
    }

    private static PrivateKey parseKey(String pem) throws GeneralSecurityException {
        String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }
}
