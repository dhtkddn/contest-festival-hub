package kr.yeollimpyo.common.mail;

/** 메일 한 통 보내기. 테스트에서는 받은 메일을 모으는 구현으로 바꿔 끼운다. */
public interface MailPort {

    /** @throws RuntimeException 보내지 못했을 때 */
    void send(String to, String subject, String text);
}
