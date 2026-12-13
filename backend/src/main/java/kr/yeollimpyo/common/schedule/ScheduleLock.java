package kr.yeollimpyo.common.schedule;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 정해진 시각에 도는 일이 두 번 돌지 않게 한다(ADR-0026).
 * 배포 중에는 앞 버전과 새 버전이 잠깐 함께 떠 있다. 그때 9시가 되면 둘 다 알림을 보내려 든다.
 * Redis에 "내가 한다"는 표시를 먼저 남긴 쪽만 일을 한다. 일이 끝나도 표시는 풀지 않고 시간이 지나면 사라지게 둔다
 * (일이 금방 끝나도 다른 쪽이 뒤늦게 다시 시작하지 않게). 일이 실패하면 표시를 지운다.
 * 남는 틈: 일을 하던 인스턴스가 배포로 내려가면 그날 남은 알림은 가지 않는다. 그때는 손으로 한 번 돌린다
 * ({@code app-command.sh send-notifications}. 보낸 것은 발송 기록으로 걸러져 다시 가지 않는다).
 */
@Component
public class ScheduleLock {

    private static final Logger log = LoggerFactory.getLogger(ScheduleLock.class);

    private final StringRedisTemplate redis;

    public ScheduleLock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * @return 이번에 일을 했으면 true
     */
    public boolean runOnce(String name, Duration hold, Runnable job) {
        Boolean mine;
        try {
            mine = redis.opsForValue().setIfAbsent("lock:schedule:" + name, "1", hold);
        } catch (RuntimeException e) {
            // Redis가 안 될 때 일을 건너뛰면 알림이 아예 안 간다. 알림은 발송 기록으로 중복을 막으므로 그냥 돈다
            log.warn("일정 잠금을 잡지 못해 그대로 실행합니다: {} ({})", name, e.getClass().getSimpleName());
            mine = true;
        }
        if (!Boolean.TRUE.equals(mine)) {
            log.info("다른 인스턴스가 이미 실행 중이라 건너뜁니다: {}", name);
            return false;
        }
        try {
            job.run();
        } catch (RuntimeException e) {
            // 일이 실패했으면 표시를 지운다. 남겨 두면 다른 인스턴스나 손으로 돌린 실행이 "이미 했다"고 보고 건너뛴다
            try {
                redis.delete("lock:schedule:" + name);
            } catch (RuntimeException ignored) {
                // 못 지워도 시간이 지나면 사라진다
            }
            throw e;
        }
        return true;
    }
}
