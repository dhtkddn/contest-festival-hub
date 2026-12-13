package kr.yeollimpyo.sample;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import kr.yeollimpyo.common.config.AppEnvironment;
import kr.yeollimpyo.importer.InitialDataImporter;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 부하 시험용 회원·찜(브리프 12절). 가짜임이 드러나야 하고, 다시 돌려도 늘지 않아야 하고, prod에서는 거부해야 한다. */
@SpringBootTest(properties = "app.environment=local")
@Import(IntegrationTestContainers.class)
class LoadTestDataIT {

    @Autowired
    LoadTestDataService loadTest;

    @Autowired
    SampleDataService samples;

    @Autowired
    InitialDataImporter importer;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordEncoder encoder;

    long count(String sql) {
        return jdbc.sql(sql).query(Long.class).single();
    }

    @Test
    void makesMarkedMembersAndBookmarksOnce() {
        importer.importAll(Path.of("../data/initial"));
        samples.generate(50, 7L);
        long realBookmarks = count("SELECT COUNT(*) FROM bookmark b JOIN member m ON m.id = b.member_id "
                + "WHERE m.email NOT LIKE '%@loadtest.invalid'");

        LoadTestDataService.Result first = loadTest.generate(30, 5, "시험용-비밀번호-1234", 42L);
        LoadTestDataService.Result second = loadTest.generate(30, 5, "시험용-비밀번호-1234", 42L);

        assertThat(first).isEqualTo(new LoadTestDataService.Result(30, 150));
        assertThat(second).isEqualTo(new LoadTestDataService.Result(0, 0));
        assertThat(count("SELECT COUNT(*) FROM member WHERE email LIKE 'load%@loadtest.invalid'")).isEqualTo(30);
        // .invalid는 실제로 메일이 갈 수 없는 주소다(RFC 2606). 이름에도 표시한다
        assertThat(count("SELECT COUNT(*) FROM member WHERE email LIKE '%@loadtest.invalid' "
                + "AND (nickname NOT LIKE '[시험]%' OR email_verified_at IS NULL)")).isZero();
        // 알림은 모두 꺼져 있다. 아침 알림 작업이 시험 회원에게 메일을 보내려 들지 않는다
        assertThat(count("SELECT COUNT(*) FROM notification_setting s JOIN member m ON m.id = s.member_id "
                + "WHERE m.email LIKE '%@loadtest.invalid' AND s.email_enabled = FALSE AND s.push_enabled = FALSE "
                + "AND s.d7 = FALSE AND s.d3 = FALSE AND s.d1 = FALSE AND s.d0 = FALSE AND s.festival_eve = FALSE")).isEqualTo(30);
        // 찜은 견본 공모전에만 건다. 진짜 공모전의 찜 수를 부풀리지 않는다
        assertThat(count("SELECT COUNT(*) FROM bookmark b JOIN member m ON m.id = b.member_id "
                + "JOIN contest c ON c.id = b.target_id WHERE m.email LIKE '%@loadtest.invalid' "
                + "AND b.target_type = 'CONTEST' AND c.is_sample = TRUE")).isEqualTo(150);
        assertThat(count("SELECT COUNT(*) FROM bookmark b JOIN member m ON m.id = b.member_id "
                + "WHERE m.email NOT LIKE '%@loadtest.invalid'")).isEqualTo(realBookmarks);
        String hash = jdbc.sql("SELECT password_hash FROM member WHERE email = 'load00001@loadtest.invalid'")
                .query(String.class).single();
        assertThat(encoder.matches("시험용-비밀번호-1234", hash)).isTrue();
    }

    @Test
    void refusesInProdAndWithoutSampleContestsOrPassword() {
        assertThatThrownBy(() -> SampleGuard.check(AppEnvironment.PROD)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> loadTest.generate(10, 5, "짧음", 1L)).isInstanceOf(IllegalArgumentException.class);
    }
}
