package kr.yeollimpyo.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kr.yeollimpyo.common.mail.MailPort;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** 통합 테스트에서 실제로 보내는 대신 메일을 모아 둔다. */
@TestConfiguration(proxyBeanMethods = false)
public class CapturedMails {

    public record Mail(String to, String subject, String text) {
        /** 메일 본문의 링크에서 token 값을 꺼낸다. */
        public String token() {
            Matcher m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(text);
            if (!m.find()) throw new AssertionError("메일에 토큰이 없습니다: " + text);
            return m.group(1);
        }
    }

    public static class Mailbox implements MailPort {
        private final List<Mail> mails = new CopyOnWriteArrayList<>();
        /** true면 메일 서버 장애처럼 보내기가 실패한다. */
        public volatile boolean failing;

        @Override
        public void send(String to, String subject, String text) {
            if (failing) throw new IllegalStateException("메일 서버에 닿지 않음(테스트)");
            mails.add(new Mail(to, subject, text));
        }

        public List<Mail> all() {
            return List.copyOf(mails);
        }

        public void clear() {
            failing = false;
            mails.clear();
        }
    }

    @Bean
    @Primary
    Mailbox mailbox() {
        return new Mailbox();
    }
}
