package kr.yeollimpyo.common.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/** 배포 중 두 인스턴스가 같은 시각에 같은 일을 시작해도 한 번만 돈다. */
class ScheduleLockTest {

    @SuppressWarnings("unchecked")
    final ValueOperations<String, String> values = mock(ValueOperations.class);
    final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    final AtomicInteger runs = new AtomicInteger();

    @Test
    void onlyTheFirstInstanceRunsTheJob() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(eq("lock:schedule:notify"), anyString(), any(Duration.class))).thenReturn(true, false);
        ScheduleLock lock = new ScheduleLock(redis);

        boolean first = lock.runOnce("notify", Duration.ofMinutes(30), runs::incrementAndGet);
        boolean second = lock.runOnce("notify", Duration.ofMinutes(30), runs::incrementAndGet);

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(runs).hasValue(1);
    }

    @Test
    void whenRedisIsDownTheJobStillRuns() {
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("연결 안 됨"));

        assertThat(new ScheduleLock(redis).runOnce("notify", Duration.ofMinutes(30), runs::incrementAndGet)).isTrue();
        assertThat(runs).hasValue(1);
    }

    @Test
    void aFailedJobReleasesTheLockSoItCanBeRunAgain() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        ScheduleLock lock = new ScheduleLock(redis);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> lock.runOnce("notify", Duration.ofMinutes(30), () -> {
            throw new IllegalStateException("메일 서버 오류");
        })).isInstanceOf(IllegalStateException.class);

        org.mockito.Mockito.verify(redis).delete("lock:schedule:notify");
    }
}
