package kr.yeollimpyo.common.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class TimeConfigTest {

    @Test
    void clockZoneIsSeoulEvenWhenJvmDefaultIsUtc() {
        // 테스트 작업은 user.timezone=UTC로 돈다(build.gradle.kts). 서버 시간대와 무관해야 한다.
        Clock clock = new TimeConfig().clock();

        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
    }
}
