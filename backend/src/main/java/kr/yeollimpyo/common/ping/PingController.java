package kr.yeollimpyo.common.ping;

import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 웹과 앱이 API에 닿는지 확인하는 가장 작은 엔드포인트. */
@RestController
class PingController {

    private final Clock clock;

    PingController(Clock clock) {
        this.clock = clock;
    }

    @GetMapping("/api/v1/ping")
    PingResponse ping() {
        return new PingResponse("ok", OffsetDateTime.now(clock));
    }

    record PingResponse(String status, OffsetDateTime serverTime) {}
}
