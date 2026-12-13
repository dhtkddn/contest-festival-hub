package kr.yeollimpyo.member.application;

import java.security.SecureRandom;
import java.util.Base64;

/** 메일 토큰과 리프레시 토큰에 쓰는 추측할 수 없는 값(32바이트, URL에 넣을 수 있는 Base64). */
final class RandomTokens {

    private static final SecureRandom RANDOM = new SecureRandom();

    private RandomTokens() {}

    static String next() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
