package kr.yeollimpyo.linkcheck;

import java.time.Duration;
import kr.yeollimpyo.common.schedule.ScheduleLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** 매일 새벽 4시(한국 시각)에 링크를 점검한다. 사람이 덜 쓰는 시간에 돌린다. */
@Configuration(proxyBeanMethods = false)
public class LinkCheckSchedule {

    @Bean
    SafeLinkProbe safeLinkProbe() {
        return new SafeLinkProbe();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication
    @ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
    static class Daily {

        private final LinkCheckService service;
        private final ScheduleLock lock;

        Daily(LinkCheckService service, ScheduleLock lock) {
            this.service = service;
            this.lock = lock;
        }

        @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
        public void checkDaily() {
            lock.runOnce("link-check", Duration.ofHours(1), service::run);
        }
    }
}
