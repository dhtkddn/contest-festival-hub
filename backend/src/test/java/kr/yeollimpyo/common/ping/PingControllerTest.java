package kr.yeollimpyo.common.ping;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(PingController.class)
@AutoConfigureMockMvc(addFilters = false) // 응답 내용만 본다. 로그인 없이 열리는지는 MeIT가 확인한다
@Import(PingControllerTest.FixedClock.class)
class PingControllerTest {

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-13T00:00:00Z"), ZoneId.of("Asia/Seoul"));
        }
    }

    @Autowired
    MockMvcTester mvc;

    @Test
    void pingReturnsServerTimeWithSeoulOffset() {
        assertThat(mvc.get().uri("/api/v1/ping"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.serverTime")
                .isEqualTo("2026-12-13T09:00:00+09:00");
    }
}
