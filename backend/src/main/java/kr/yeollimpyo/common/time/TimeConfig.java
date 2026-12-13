package kr.yeollimpyo.common.time;

import java.time.Clock;
import java.time.ZoneId;
import kr.yeollimpyo.common.config.AppEnvironment;
import kr.yeollimpyo.common.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 모든 날짜 계산(D-day, 접수 상태, 알림 시각)은 이 Clock으로 한다.
 * 서버 기본 시간대에 기대지 않고 한국 시간을 명시하고, 테스트에서는 고정 Clock으로 바꿔 끼운다.
 * 로컬에서는 app.clock.fixed-instant로 기준 시각을 고정해 화면을 확인할 수 있다(ADR-0013).
 */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

    public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock(AppProperties props) {
        var fixed = props.clock() == null ? null : props.clock().fixedInstant();
        if (fixed == null) {
            return Clock.system(SEOUL);
        }
        if (props.environment() != AppEnvironment.LOCAL) {
            throw new IllegalStateException(
                    "app.clock.fixed-instant는 local 환경에서만 쓸 수 있습니다. 현재: " + props.environment());
        }
        return Clock.fixed(fixed.toInstant(), SEOUL);
    }
}
