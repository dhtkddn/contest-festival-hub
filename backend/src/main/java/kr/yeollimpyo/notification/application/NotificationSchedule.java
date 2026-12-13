package kr.yeollimpyo.notification.application;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import kr.yeollimpyo.common.schedule.ScheduleLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 매일 오전 9시(한국 시각)에 찜 알림을 보낸다.
 * 웹 서버로 뜰 때만 돈다(가져오기 명령 모드에서는 돌지 않는다). 테스트는 app.scheduling.enabled=false로 끈다.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnWebApplication
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationSchedule {

    private final DailyNotificationService service;
    private final Clock clock;
    private final ScheduleLock lock;

    public NotificationSchedule(DailyNotificationService service, Clock clock, ScheduleLock lock) {
        this.service = service;
        this.clock = clock;
        this.lock = lock;
    }

    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Seoul")
    public void sendDaily() {
        lock.runOnce("daily-notifications", Duration.ofMinutes(30), () -> service.run(LocalDateTime.now(clock)));
    }
}
