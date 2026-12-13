package kr.yeollimpyo.linkcheck;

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

        Daily(LinkCheckService service) {
            this.service = service;
        }

        @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
        public void checkDaily() {
            service.run();
        }
    }
}
