package kr.yeollimpyo.common.mail;

import kr.yeollimpyo.common.config.AppProperties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** SMTP 발송. 로컬은 Mailpit, 운영은 메일 서비스(ADR-0008)로 설정만 바꾼다. */
@Component
public class SmtpMailSender implements MailPort {

    private final JavaMailSender sender;
    private final AppProperties props;

    public SmtpMailSender(JavaMailSender sender, AppProperties props) {
        this.sender = sender;
        this.props = props;
    }

    @Override
    public void send(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(props.mail().from());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        sender.send(message);
    }
}
