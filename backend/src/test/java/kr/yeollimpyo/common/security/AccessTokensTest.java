package kr.yeollimpyo.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import kr.yeollimpyo.common.config.AppEnvironment;
import kr.yeollimpyo.common.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

class AccessTokensTest {

    static final String SECRET = "unit-test-secret-0123456789-0123456789";

    @Test
    void issuedTokenCarriesOnlyMemberIdAndRoleAndExpiresInFifteenMinutes() {
        AccessTokens tokens = new AccessTokens(props(AppEnvironment.PROD, SECRET));

        Jwt jwt = tokens.decoder().decode(tokens.issue(42, "USER"));

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("USER");
        assertThat(jwt.getClaims().keySet()).containsExactlyInAnyOrder("sub", "role", "iat", "exp");
        assertThat(java.time.Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).hasMinutes(15);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String foreign = new AccessTokens(props(AppEnvironment.PROD, "another-secret-0123456789-0123456789!")).issue(42, "USER");

        assertThatThrownBy(() -> new AccessTokens(props(AppEnvironment.PROD, SECRET)).decoder().decode(foreign))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void missingOrShortSecretStopsStartupOutsideLocal() {
        assertThatThrownBy(() -> new AccessTokens(props(AppEnvironment.PROD, "")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("AUTH_JWT_SECRET");
        assertThatThrownBy(() -> new AccessTokens(props(AppEnvironment.STAGING, " ")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new AccessTokens(props(AppEnvironment.PROD, "too-short")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("32바이트");
    }

    @Test
    void localWithoutSecretUsesARandomKeyPerStart() {
        AccessTokens first = new AccessTokens(props(AppEnvironment.LOCAL, ""));
        AccessTokens second = new AccessTokens(props(AppEnvironment.LOCAL, ""));

        assertThat(first.decoder().decode(first.issue(1, "USER")).getSubject()).isEqualTo("1");
        assertThatThrownBy(() -> second.decoder().decode(first.issue(1, "USER"))).isInstanceOf(JwtException.class);
    }

    private static AppProperties props(AppEnvironment env, String secret) {
        return new AppProperties("열림표", env, new AppProperties.ClockProperties(null), "http://localhost:5173",
                new AppProperties.AuthProperties(secret, true), new AppProperties.MailProperties("no-reply@localhost", "열림표"));
    }
}
