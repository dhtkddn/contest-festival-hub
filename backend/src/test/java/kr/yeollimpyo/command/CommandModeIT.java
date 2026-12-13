package kr.yeollimpyo.command;

import static org.assertj.core.api.Assertions.assertThat;

import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import kr.yeollimpyo.importer.publicdata.PublicFestivalImporter;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.context.annotation.Import;

/**
 * 가져오기 명령은 웹 서버 없이(--spring.main.web-application-type=none) 뜬다.
 * 웹 전용 설정(보안 필터 등)이 이 방식의 시작을 막지 않는지 확인한다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = "app.environment=local")
@Import(IntegrationTestContainers.class)
class CommandModeIT {

    @Autowired ApplicationContext context;

    @Test
    void startsWithoutAWebServer() {
        assertThat(context.getBeanNamesForType(PublicFestivalImporter.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(SecurityFilterChain.class)).isEmpty();
    }
}
