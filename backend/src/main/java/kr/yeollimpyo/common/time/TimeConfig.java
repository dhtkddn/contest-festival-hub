package kr.yeollimpyo.common.time;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 모든 날짜 계산(D-day, 접수 상태, 알림 시각)은 이 Clock으로 한다.
 * 서버 기본 시간대에 기대지 않고 한국 시간을 명시하고, 테스트에서는 고정 Clock으로 바꿔 끼운다.
 */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

    public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        return Clock.system(SEOUL);
    }
}
