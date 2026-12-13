package kr.yeollimpyo.feedback;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import kr.yeollimpyo.common.ratelimit.RateLimiter;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 의견 보내기(간단형): 한 줄 의견과 선택형 질문 하나. 로그인 없이 받고 횟수를 제한한다.
 * 누가 보냈는지는 저장하지 않는다. 글은 글자 그대로 저장하고, 보여 줄 때 이스케이프한다.
 */
@Tag(name = "의견")
@RestController
@RequestMapping("/api/v1/feedback")
public class FeedbackController {

    public static final int MESSAGE_MAX = 500;

    /** "찾던 정보를 찾았나요?"의 답. */
    public enum Found { FOUND, PARTLY, NOT_FOUND }

    public record FeedbackRequest(
            @NotBlank(message = "의견을 적어 주세요.")
            @Size(max = MESSAGE_MAX, message = "의견은 500자까지 보낼 수 있어요.") String message,
            @Nullable Found found) {}

    private final JdbcClient jdbc;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    public FeedbackController(JdbcClient jdbc, RateLimiter rateLimiter, Clock clock) {
        this.jdbc = jdbc;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    @Operation(summary = "의견 보내기", description = "한 시간에 5번까지.")
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void send(@Valid @RequestBody FeedbackRequest body, HttpServletRequest request) {
        rateLimiter.check("feedback-ip", request.getRemoteAddr(), 5, Duration.ofHours(1));
        jdbc.sql("INSERT INTO feedback (message, choice_answer, created_at) VALUES (?, ?, ?)")
                .params(body.message().strip(), body.found() == null ? null : body.found().name(),
                        LocalDateTime.now(clock))
                .update();
    }
}
