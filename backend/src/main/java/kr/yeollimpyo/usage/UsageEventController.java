package kr.yeollimpyo.usage;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.ratelimit.RateLimiter;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

/**
 * 개인 식별 없는 사용 기록(브리프 3.2절 확인 지표용). 회원 번호·IP·주소 전체는 받지도 저장하지도 않는다.
 * anonId는 브라우저가 만든 임의 값이고 회원과 잇지 않는다.
 */
@Tag(name = "사용 기록")
@RestController
@RequestMapping("/api/v1/events")
public class UsageEventController {

    static final int MAX_PROPS = 8;
    static final int MAX_KEY = 30;
    static final int MAX_VALUE = 100;

    public enum Type {
        /** 목록을 봄. props: kind(contests|festivals) */
        LIST_VIEW,
        /** 필터를 바꿈. props: kind, filter(바꾼 필터 이름) */
        FILTER_APPLY,
        /** 상세를 봄. props: kind, from(list|direct) */
        DETAIL_VIEW,
        /** 상세의 일정표가 화면에 보임. props: kind */
        SCHEDULE_VIEW,
        /** 바깥 링크를 누름. props: kind, link(apply|source|official) */
        OUTBOUND_CLICK,
        /** 첫 방문에서 학교급을 고름. props: level */
        SCHOOL_LEVEL_PICK,
        /** 알림 설정을 바꿈. props: email(on|off), push(on|off) */
        NOTIFICATION_SETTING,
        /** 서비스에 들어옴. props: source(링크의 utm_source. 없으면 none), medium(있을 때만) */
        LANDING
    }

    public record Event(@NotNull Type type, @Nullable @Size(max = MAX_PROPS) Map<String, String> props) {}

    public record Batch(@NotNull String anonId, @NotEmpty @Size(max = 20) List<@Valid @NotNull Event> events) {}

    private final JdbcClient jdbc;
    private final RateLimiter rateLimiter;
    private final ObjectMapper json;
    private final Clock clock;

    public UsageEventController(JdbcClient jdbc, RateLimiter rateLimiter, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.rateLimiter = rateLimiter;
        this.json = json;
        this.clock = clock;
    }

    @Operation(summary = "사용 기록 보내기", description = "여러 건을 묶어 보낸다(한 번에 20건, 1분에 30번까지).")
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void record(@Valid @RequestBody Batch body, HttpServletRequest request) {
        rateLimiter.check("events-ip", request.getRemoteAddr(), 30, Duration.ofMinutes(1));
        String anonId = uuid(body.anonId());
        body.events().forEach(UsageEventController::checkLanding);
        List<String> props = body.events().stream().map(e -> props(e.props())).toList(); // 하나라도 잘못되면 아무것도 넣지 않는다
        LocalDateTime now = LocalDateTime.now(clock);
        for (int i = 0; i < props.size(); i++) {
            jdbc.sql("INSERT INTO usage_event (anon_id, type, props, at) VALUES (?, ?, ?, ?)")
                    .params(anonId, body.events().get(i).type().name(), props.get(i), now).update();
        }
    }

    private static String uuid(String value) {
        try {
            return UUID.fromString(value).toString();
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("anonId 형식이 올바르지 않아요.");
        }
    }

    private @Nullable String props(@Nullable Map<String, String> props) {
        if (props == null || props.isEmpty()) return null;
        props.forEach((k, v) -> {
            if (k.length() > MAX_KEY || v == null || v.length() > MAX_VALUE) {
                throw new BadRequestException("사용 기록 값이 너무 길어요.");
            }
        });
        return json.writeValueAsString(props);
    }

    private static final java.util.regex.Pattern TAG = java.util.regex.Pattern.compile("[a-z0-9_-]{1,30}");

    /** 들어온 곳 표시는 정해진 글자만 받는다(웹이 그렇게 다듬어 보낸다). 아무 글이나 현황 화면에 쌓이지 않게. */
    private static void checkLanding(Event event) {
        if (event.type() != Type.LANDING || event.props() == null) return;
        for (String key : List.of("source", "medium")) {
            String value = event.props().get(key);
            if (value != null && !TAG.matcher(value).matches()) {
                throw new BadRequestException("들어온 곳 표시 형식이 올바르지 않아요.");
            }
        }
    }
}
