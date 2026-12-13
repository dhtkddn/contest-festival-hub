package kr.yeollimpyo.common.security;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import kr.yeollimpyo.common.config.AppEnvironment;
import kr.yeollimpyo.common.config.AppProperties;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/**
 * 액세스 토큰(HS256 JWT, 15분) 발급과 검증(ADR-0020).
 * 내용은 회원 번호와 권한뿐이다. 이메일 같은 개인 정보는 넣지 않는다.
 */
@Component
public class AccessTokens {

    public static final Duration TTL = Duration.ofMinutes(15);
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final byte[] secret;

    public AccessTokens(AppProperties props) {
        this.secret = secret(props);
        SecretKey key = new SecretKeySpec(secret, "HmacSHA256");
        this.encoder = NimbusJwtEncoder.withSecretKey(key).build();
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private static byte[] secret(AppProperties props) {
        String configured = props.auth().jwtSecret();
        if (configured == null || configured.isBlank()) {
            if (props.environment() != AppEnvironment.LOCAL) {
                throw new IllegalStateException("AUTH_JWT_SECRET이 비어 있습니다. local이 아니면 반드시 설정해야 합니다.");
            }
            byte[] random = new byte[MIN_SECRET_BYTES]; // 로컬: 뜰 때마다 새 키. 다시 띄우면 로그인이 풀린다
            new SecureRandom().nextBytes(random);
            return random;
        }
        byte[] bytes = configured.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("AUTH_JWT_SECRET은 32바이트 이상이어야 합니다.");
        }
        return bytes;
    }

    public String issue(long memberId, String role) {
        return issue(String.valueOf(memberId), role, TTL);
    }

    /** 회원이 아닌 주체(관리자)의 토큰. 권한 이름이 달라 회원 주소와 관리자 주소가 서로의 토큰을 받지 않는다. */
    public String issue(String subject, String role, Duration ttl) {
        // 검증 쪽이 실제 시각으로 만료를 보므로, 고정 시계(로컬 화면 확인)와 무관하게 실제 시각으로 만든다
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(subject)
                .claim("role", role)
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    /**
     * 다른 용도(수신 거부 링크 서명 등)에 쓸 키를 서버 비밀 키에서 끌어낸다.
     * 용도마다 키가 달라, 한 용도의 서명을 다른 용도에 돌려 쓸 수 없다.
     */
    public byte[] deriveKey(String purpose) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(("derive:" + purpose).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public JwtDecoder decoder() {
        return decoder;
    }
}
