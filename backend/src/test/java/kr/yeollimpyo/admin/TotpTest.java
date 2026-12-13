package kr.yeollimpyo.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import kr.yeollimpyo.admin.application.Totp;
import org.junit.jupiter.api.Test;

class TotpTest {

    /** RFC 6238 부록 B의 SHA-1 시험 비밀 값. */
    static final byte[] SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void matchesTheRfc6238TestVectorsTruncatedToSixDigits() {
        // RFC의 8자리 값 94287082, 07081804, 14050471, 89005924의 뒤 6자리
        assertThat(Totp.code(SECRET, Totp.step(59L))).isEqualTo("287082");
        assertThat(Totp.code(SECRET, Totp.step(1111111109L))).isEqualTo("081804");
        assertThat(Totp.code(SECRET, Totp.step(1111111111L))).isEqualTo("050471");
        assertThat(Totp.code(SECRET, Totp.step(1234567890L))).isEqualTo("005924");
    }

    @Test
    void acceptsTheNeighbouringStepsOnly() {
        long t = 1111111111L;
        String code = Totp.code(SECRET, Totp.step(t));
        assertThat(Totp.matchingStep(SECRET, code, t)).isEqualTo(Totp.step(t));
        assertThat(Totp.matchingStep(SECRET, code, t + 30)).isEqualTo(Totp.step(t));
        assertThat(Totp.matchingStep(SECRET, code, t - 30)).isEqualTo(Totp.step(t));
        assertThat(Totp.matchingStep(SECRET, code, t + 61)).isEqualTo(-1);
        assertThat(Totp.matchingStep(SECRET, "000000", t)).isEqualTo(-1);
        assertThat(Totp.matchingStep(SECRET, "12345", t)).isEqualTo(-1);
        assertThat(Totp.matchingStep(SECRET, null, t)).isEqualTo(-1);
    }

    @Test
    void base32MatchesTheRfc4648TestVectors() {
        assertThat(Totp.base32("foobar".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXW6YTBOI");
        assertThat(Totp.base32("fo".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXQ");
        assertThat(Totp.otpauthUri("열림표", "a@b.c", SECRET))
                .startsWith("otpauth://totp/%EC%97%B4%EB%A6%BC%ED%91%9C:a%40b.c?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&issuer=");
    }
}
