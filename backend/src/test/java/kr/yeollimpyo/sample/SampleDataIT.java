package kr.yeollimpyo.sample;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import kr.yeollimpyo.common.config.AppEnvironment;
import kr.yeollimpyo.common.config.AppProperties;
import kr.yeollimpyo.importer.InitialDataImporter;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(properties = "app.environment=local")
@Import(IntegrationTestContainers.class)
class SampleDataIT {

    @Autowired
    SampleDataService samples;

    @Autowired
    InitialDataImporter importer;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    AppProperties props;

    @Test
    void generates200SamplesOnceAndKeepsThemSeparateFromRealData() {
        assertThat(props.environment()).isEqualTo(AppEnvironment.LOCAL);
        importer.importAll(Path.of("../data/initial"));
        jdbc.sql("DELETE FROM contest WHERE is_sample = TRUE").update();

        int first = samples.generate(200, 42L);
        int second = samples.generate(200, 42L);

        assertThat(first).isEqualTo(200);
        assertThat(second).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest WHERE is_sample = TRUE").query(Long.class).single())
                .isEqualTo(200);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest WHERE is_sample = TRUE AND title NOT LIKE '[견본] %'")
                .query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest WHERE is_sample = FALSE").query(Long.class).single())
                .isEqualTo(12);
    }

    @Test
    void generatesSampleFestivalsOnceWithMarkedNamesAndNoFakeAddresses() {
        jdbc.sql("DELETE FROM festival WHERE is_sample = TRUE").update();

        int first = samples.generateFestivals(150, 42L);
        int second = samples.generateFestivals(150, 42L);

        assertThat(first).isEqualTo(150);
        assertThat(second).isZero();
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM festival WHERE is_sample = TRUE
                AND (name NOT LIKE '[견본] %' OR source <> 'SAMPLE' OR road_address IS NOT NULL OR latitude IS NOT NULL)""")
                .query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COUNT(DISTINCT sido_code) FROM festival WHERE is_sample = TRUE")
                .query(Long.class).single()).isGreaterThan(8);
    }

    @Test
    void prodPropertiesAreRefusedByTheGuard() {
        assertThatThrownBy(() -> SampleGuard.check(AppEnvironment.PROD)).isInstanceOf(IllegalStateException.class);
    }
}
