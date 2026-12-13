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
 */
@ConfigurationProperties("app")
public record AppProperties(
        @DefaultValue("열림표") String name,
        @DefaultValue("PROD") AppEnvironment environment,
        @DefaultValue ClockProperties clock) {

    /** @param fixedInstant 설정하면 이 시각에 멈춘 시계를 쓴다. LOCAL에서만 허용 */
    public record ClockProperties(OffsetDateTime fixedInstant) {}
}
