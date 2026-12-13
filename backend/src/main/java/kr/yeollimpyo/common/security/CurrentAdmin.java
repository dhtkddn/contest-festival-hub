package kr.yeollimpyo.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

/** 관리자 토큰의 주체는 "admin:번호"다. 회원 번호와 섞이지 않게 접두어를 둔다. */
public final class CurrentAdmin {

    public static final String PREFIX = "admin:";

    private CurrentAdmin() {}

    public static String subject(long adminId) {
        return PREFIX + adminId;
    }

    public static long id(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null || !subject.startsWith(PREFIX)) {
            throw new IllegalStateException("관리자 토큰이 아닙니다.");
        }
        return Long.parseLong(subject.substring(PREFIX.length()));
    }
}
