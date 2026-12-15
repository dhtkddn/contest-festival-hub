package kr.yeollimpyo.member.application;

import java.time.Duration;
import kr.yeollimpyo.common.schedule.ScheduleLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** 매일 새벽 4시 30분(한국 시각)에 인증하지 않은 가입 정보를 정리한다. 웹 서버로 뜰 때만 돈다. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class UnverifiedMemberCleanupSchedule {

    private final UnverifiedMemberCleanup cleanup;
    private final ScheduleLock lock;

    public UnverifiedMemberCleanupSchedule(UnverifiedMemberCleanup cleanup, ScheduleLock lock) {
        this.cleanup = cleanup;
        this.lock = lock;
    }

    @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Seoul")
    public void cleanDaily() {
        lock.runOnce("unverified-member-cleanup", Duration.ofMinutes(30), cleanup::run);
    }
}
