package kr.yeollimpyo.common.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import kr.yeollimpyo.common.config.AppProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** SMTP 발송. 로컬은 Mailpit, 운영은 메일 서비스(ADR-0008)로 설정만 바꾼다. */
@Component
public class SmtpMailSender implements MailPort {

    private final JavaMailSender sender;
    private final String from;
    private final String fromName;

    @Autowired
    public SmtpMailSender(JavaMailSender sender, AppProperties props) {
        // 보내는 사람 이름은 서비스 이름(app.name, 한 곳에서만 정한다)을 쓴다
        this(sender, props.mail().from(), props.name());
    }

    SmtpMailSender(JavaMailSender sender, String from, String fromName) {
        this.sender = sender;
        this.from = from;
        this.fromName = fromName;
    }

    @Override
    public void send(String to, String subject, String text) {
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            // 이름이 있으면 메일함에 "열림표 <주소>"로 보인다
            if (fromName == null || fromName.isBlank()) {
                helper.setFrom(from);
            } else {
                helper.setFrom(from, fromName.strip());
            }
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, false);
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new MailPreparationException(e);
        }
        sender.send(message);
    }
}
