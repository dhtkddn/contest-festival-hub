package kr.yeollimpyo.common.error;

/** 사용자가 고칠 수 있는 잘못된 요청(400). 메시지는 그대로 응답 detail에 실린다. */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
