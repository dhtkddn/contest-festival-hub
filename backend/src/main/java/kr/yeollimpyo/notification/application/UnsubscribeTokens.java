package kr.yeollimpyo.notification.application;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import kr.yeollimpyo.common.security.AccessTokens;
import org.springframework.stereotype.Component;

/**
 * 메일의 수신 거부 링크에 싣는 값: "회원번호.서명"(ADR-0021).
 * 서버만 아는 키로 서명해서, 번호를 바꿔 남의 알림을 끌 수 없다. 로그인 없이 쓰고 만료가 없다.
 */
@Component
public class UnsubscribeTokens {

    private final byte[] key;

    public UnsubscribeTokens(AccessTokens tokens) {
        this.key = tokens.deriveKey("unsubscribe");
    }

    public String issue(long memberId) {
        return memberId + "." + sign(String.valueOf(memberId));
    }

    /** @return 서명이 맞으면 회원 번호 */
    public OptionalLong verify(String token) {
        int dot = token == null ? -1 : token.indexOf('.');
        if (dot <= 0 || dot > 19) return OptionalLong.empty();
        String id = token.substring(0, dot);
        if (!id.chars().allMatch(c -> c >= '0' && c <= '9')) return OptionalLong.empty();
        byte[] expected = sign(id).getBytes(StandardCharsets.US_ASCII);
        byte[] given = token.substring(dot + 1).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, given)) return OptionalLong.empty(); // 걸리는 시간이 값에 따라 달라지지 않는 비교
        try {
            return OptionalLong.of(Long.parseLong(id));
        } catch (NumberFormatException e) {
            return OptionalLong.empty();
        }
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
