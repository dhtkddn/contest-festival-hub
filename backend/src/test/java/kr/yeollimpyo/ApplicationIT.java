package kr.yeollimpyo;

import static org.assertj.core.api.Assertions.assertThat;

import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class ApplicationIT {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvcTester mvc;

    @Test
    void flywayAppliesBaselineMigration() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where version = '1' and success = 1", Integer.class);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void healthIsUpWithRealDatabaseAndRedis() {
        assertThat(mvc.get().uri("/actuator/health"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("UP");
    }

    @Test
    void unknownApiPathReturnsProblemDetails() {
        assertThat(mvc.get().uri("/api/v1/no-such-path"))
                .hasStatus(404)
                .hasContentType("application/problem+json")
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo(404);
    }

    @Test
    void sensitiveActuatorEndpointsAreNotExposed() {
        assertThat(mvc.get().uri("/actuator/env")).hasStatus(404);
        assertThat(mvc.get().uri("/actuator/beans")).hasStatus(404);
    }

    @Test
    void apiDocsAreOffByDefault() {
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatus(404);
        assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatus(404);
    }

    @Test
    void errorResponseDoesNotLeakStackTrace() {
        assertThat(mvc.get().uri("/api/v1/no-such-path"))
                .bodyText()
                .doesNotContain("Exception")
                .doesNotContain("at kr.yeollimpyo");
    }
}
