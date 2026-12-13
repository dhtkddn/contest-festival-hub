package kr.yeollimpyo.common.error;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

/**
 * 상태 코드와 기계가 읽는 코드를 함께 싣는 오류(401, 403, 409, 429).
 * 메시지는 응답 detail로 나가므로 사용자에게 보여도 되는 말만 쓴다.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final @Nullable String code;
    private final @Nullable Long retryAfterSeconds;

    public ApiException(HttpStatus status, @Nullable String code, String message) {
        this(status, code, message, null);
    }

    public ApiException(HttpStatus status, @Nullable String code, String message, @Nullable Long retryAfterSeconds) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public static ApiException unauthorized(String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }

    public static ApiException tooManyRequests(long retryAfterSeconds) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS",
                "요청이 너무 많아요. 잠시 후 다시 시도해 주세요.", retryAfterSeconds);
    }

    public HttpStatus status() {
        return status;
    }

    public @Nullable String code() {
        return code;
    }

    public @Nullable Long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
