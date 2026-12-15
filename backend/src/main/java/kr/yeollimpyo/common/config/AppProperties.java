package kr.yeollimpyo.common.config;

import java.time.OffsetDateTime;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 서비스 고유 설정(application.yml의 app.*).
 *
 * @param name 서비스 이름. 한 곳에서만 정의한다(ADR-0014)
 * @param environment 실행 환경
 * @param clock 로컬 화면 확인용 고정 시각
 * @param webBaseUrl 메일 링크가 가리키는 웹 주소
 * @param auth 인증 설정
 * @param mail 메일 설정
 */
@ConfigurationProperties("app")
public record AppProperties(
        @DefaultValue("열림표") String name,
        @DefaultValue("PROD") AppEnvironment environment,
        @DefaultValue ClockProperties clock,
        @DefaultValue("http://localhost:5173") String webBaseUrl,
        @DefaultValue AuthProperties auth,
        @DefaultValue MailProperties mail) {

    /**
     * @param jwtSecret 액세스 토큰 서명 키. LOCAL에서만 비워 둘 수 있다
     * @param cookieSecure 리프레시 쿠키의 Secure 속성. http로 도는 로컬에서만 끈다
     */
    public record AuthProperties(@DefaultValue("") String jwtSecret, @DefaultValue("true") boolean cookieSecure) {}

    /**
     * @param from 보내는 사람 주소
     * @param fromName 메일함에 보이는 보내는 사람 이름. 비우면 주소만 보인다
     */
    public record MailProperties(@DefaultValue("no-reply@localhost") String from, @DefaultValue("열림표") String fromName) {}

    /** @param fixedInstant 설정하면 이 시각에 멈춘 시계를 쓴다. LOCAL에서만 허용 */
    public record ClockProperties(OffsetDateTime fixedInstant) {}
}
