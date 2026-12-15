package kr.yeollimpyo.common.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;

class SmtpMailSenderTest {

    private final JavaMailSender javaMailSender = mock(JavaMailSender.class);

    private MimeMessage sendWith(String from, String fromName) throws Exception {
        when(javaMailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        new SmtpMailSender(javaMailSender, from, fromName).send("user@example.com", "[열림표] 이메일 주소를 확인해 주세요", "첫 줄\n둘째 줄");
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMailSender).send(sent.capture());
        sent.getValue().saveChanges();
        return sent.getValue();
    }

    @Test
    void 보낸_사람에_서비스_이름을_붙인다() throws Exception {
        MimeMessage message = sendWith("no-reply@yeollimpyo.com", "열림표");

        InternetAddress from = (InternetAddress) message.getFrom()[0];
        assertThat(from.getAddress()).isEqualTo("no-reply@yeollimpyo.com");
        assertThat(from.getPersonal()).isEqualTo("열림표");
        // 한글 이름은 헤더에 그대로 실리지 않고 인코딩된다
        assertThat(message.getHeader("From", null)).startsWith("=?UTF-8?");
        assertThat(((InternetAddress) message.getAllRecipients()[0]).getAddress()).isEqualTo("user@example.com");
        assertThat(message.getSubject()).isEqualTo("[열림표] 이메일 주소를 확인해 주세요");
        assertThat(message.getContent()).isEqualTo("첫 줄\n둘째 줄");
        assertThat(message.getContentType()).startsWith("text/plain").containsIgnoringCase("UTF-8");
    }

    @Test
    void 이름이_비어_있으면_주소만_쓴다() throws Exception {
        MimeMessage message = sendWith("no-reply@yeollimpyo.com", " ");

        InternetAddress from = (InternetAddress) message.getFrom()[0];
        assertThat(from.getAddress()).isEqualTo("no-reply@yeollimpyo.com");
        assertThat(from.getPersonal()).isNull();
    }
}
