package kr.yeollimpyo.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

/** 토큰에서 회원 번호를 꺼낸다. 컨트롤러는 주소의 값이 아니라 이 값으로만 "나"를 정한다. */
public final class CurrentMember {

    private CurrentMember() {}

    public static long id(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
