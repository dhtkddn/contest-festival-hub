package kr.yeollimpyo.common.push;

import java.nio.file.Path;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 서비스 계정 키 파일 경로(FCM_CREDENTIALS_FILE)를 주면 FCM으로 보내고, 없으면 푸시 수단을 건너뛴다. */
@Configuration(proxyBeanMethods = false)
public class PushConfig {

    @Bean
    PushPort pushPort(@Value("${app.push.fcm.credentials-file:}") String credentialsFile, Clock clock) {
        if (credentialsFile.isBlank()) {
            return new NoopPushSender();
        }
        return new FcmPushSender(Path.of(credentialsFile), FcmPushSender.DEFAULT_BASE_URL, clock);
    }
}
