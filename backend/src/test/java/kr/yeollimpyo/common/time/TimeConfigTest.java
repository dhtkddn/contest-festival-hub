package kr.yeollimpyo.common.time;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import kr.yeollimpyo.common.config.AppEnvironment;
import kr.yeollimpyo.common.config.AppProperties;
import org.junit.jupiter.api.Test;

class TimeConfigTest {

    static AppProperties props(AppEnvironment env, OffsetDateTime fixed) {
        return new AppProperties("열림표", env, new AppProperties.ClockProperties(fixed), "http://localhost:5173",
                new AppProperties.AuthProperties("", true), new AppProperties.MailProperties("no-reply@localhost", "열림표"));
    }

    @Test
    void clockZoneIsSeoulEvenWhenJvmDefaultIsUtc() {
        // 테스트 작업은 user.timezone=UTC로 돈다(build.gradle.kts). 서버 시간대와 무관해야 한다.
        Clock clock = new TimeConfig().clock(props(AppEnvironment.PROD, null));

        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
    }

    @Test
    void localCanPinTheClockForScreenChecks() {
        // 시트의 실제 공모전 대부분이 12월 안에 마감해서, 화면 확인 때는 기준 시각을 고정한다(ADR-0013).
        OffsetDateTime fixed = OffsetDateTime.parse("2026-12-13T09:00:00+09:00");

        Clock clock = new TimeConfig().clock(props(AppEnvironment.LOCAL, fixed));

        assertThat(clock.instant()).isEqualTo(Instant.parse("2026-12-13T00:00:00Z"));
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
    }

    @Test
    void pinnedClockOutsideLocalRefusesToStart() {
        OffsetDateTime fixed = OffsetDateTime.parse("2026-12-13T09:00:00+09:00");

        assertThatThrownBy(() -> new TimeConfig().clock(props(AppEnvironment.PROD, fixed)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("local");
        assertThatThrownBy(() -> new TimeConfig().clock(props(AppEnvironment.STAGING, fixed)))
                .isInstanceOf(IllegalStateException.class);
    }
}
