package kr.yeollimpyo;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 웹 타입의 원본인 API 명세 파일(frontend/src/shared/api/openapi.json)이 서버와 같은지 확인한다.
 * API를 바꿨으면 {@code ./gradlew integrationTest --tests '*OpenApiSpecIT' -DupdateOpenApi=true}로 다시 쓰고
 * 웹에서 {@code npm run gen:api}를 돌린다.
 */
@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class OpenApiSpecIT {

    static final Path SPEC = Path.of("../frontend/src/shared/api/openapi.json");

    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;

    @Test
    void committedSpecMatchesServer() throws Exception {
        var result = mvc.get().uri("/v3/api-docs").exchange();
        assertThat(result).hasStatusOk();
        JsonNode live = json.readTree(result.getResponse().getContentAsByteArray());
        // 실행마다 바뀌는 서버 주소는 빼고 비교한다
        ((tools.jackson.databind.node.ObjectNode) live).remove("servers");
        String pretty = json.writerWithDefaultPrettyPrinter().writeValueAsString(live) + "\n";

        if (Boolean.getBoolean("updateOpenApi")) {
            Files.writeString(SPEC, pretty);
        }
        assertThat(SPEC).as("API 명세가 바뀌었습니다. -DupdateOpenApi=true로 다시 쓰세요").exists();
        assertThat(json.readTree(Files.readString(SPEC))).isEqualTo(live);
    }
}
