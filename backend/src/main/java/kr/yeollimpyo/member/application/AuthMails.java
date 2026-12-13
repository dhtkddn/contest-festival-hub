package kr.yeollimpyo.member.application;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import kr.yeollimpyo.common.config.AppProperties;
import kr.yeollimpyo.common.mail.MailPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 가입·재설정 메일. 요청 처리와 따로 보내서, 응답 시간으로 가입 여부를 짐작할 수 없게 한다(ADR-0020).
 * 실패해도 요청은 성공으로 두고(재발송으로 복구) 로그에는 주소와 토큰을 남기지 않는다.
 */
@Component
public class AuthMails {

    private static final Logger log = LoggerFactory.getLogger(AuthMails.class);

    private final MailPort mail;
    private final AppProperties props;
    private final Executor executor = Executors.newVirtualThreadPerTaskExecutor();

    public AuthMails(MailPort mail, AppProperties props) {
        this.mail = mail;
        this.props = props;
    }

    public void verification(String to, String token) {
        send(to, "이메일 주소를 확인해 주세요", """
                %s에 가입해 주셔서 고마워요.
                아래 주소를 눌러 이메일 주소를 확인하면 가입이 끝나요. 주소는 24시간 동안 쓸 수 있어요.

                %s/verify-email?token=%s

                가입한 적이 없다면 이 메일은 무시해 주세요.
                """.formatted(props.name(), props.webBaseUrl(), token));
    }

    public void alreadyRegistered(String to) {
        send(to, "이미 가입된 이메일이에요", """
                이 이메일 주소로 %s 가입 요청이 들어왔는데, 이미 가입되어 있어요.
                로그인하거나, 비밀번호가 기억나지 않으면 비밀번호 재설정을 이용해 주세요.

                %s/login

                직접 요청하지 않았다면 이 메일은 무시해 주세요. 계정은 그대로예요.
                """.formatted(props.name(), props.webBaseUrl()));
    }

    public void passwordReset(String to, String token) {
        send(to, "비밀번호를 다시 정해 주세요", """
                아래 주소에서 새 비밀번호를 정할 수 있어요. 주소는 30분 동안, 한 번만 쓸 수 있어요.

                %s/password-reset/confirm?token=%s

                직접 요청하지 않았다면 이 메일은 무시해 주세요. 비밀번호는 바뀌지 않아요.
                """.formatted(props.webBaseUrl(), token));
    }

    private void send(String to, String subject, String text) {
        String fullSubject = "[" + props.name() + "] " + subject;
        executor.execute(() -> {
            try {
                mail.send(to, fullSubject, text);
            } catch (RuntimeException e) {
                log.warn("메일을 보내지 못했습니다: {} ({})", subject, e.getClass().getSimpleName());
            }
        });
    }
}
