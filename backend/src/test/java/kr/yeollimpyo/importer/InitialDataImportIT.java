package kr.yeollimpyo.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
@Import(IntegrationTestContainers.class)
class InitialDataImportIT {

    static final Path SHEET_DIR = Path.of("../data/initial");

    @Autowired
    InitialDataImporter importer;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM contest").update();
        jdbc.sql("DELETE FROM festival").update();
        jdbc.sql("DELETE FROM category WHERE parent_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM category").update();
    }

    long count(String sql) {
        return jdbc.sql(sql).query(Long.class).single();
    }

    @Test
    void importsEveryRowOfTheSheet() {
        ImportReport report = importer.importAll(SHEET_DIR);

        assertThat(count("SELECT COUNT(*) FROM category WHERE parent_id IS NULL")).isEqualTo(9);
        assertThat(count("SELECT COUNT(*) FROM category WHERE parent_id IS NOT NULL")).isEqualTo(55);
        assertThat(count("SELECT COUNT(*) FROM contest WHERE is_sample = FALSE")).isEqualTo(12);
        assertThat(count("SELECT COUNT(*) FROM contest_schedule")).isEqualTo(24);
        assertThat(count("SELECT COUNT(*) FROM festival WHERE is_sample = FALSE")).isEqualTo(14);
        assertThat(report.contestsInserted()).isEqualTo(12);
        assertThat(report.schedulesInserted()).isEqualTo(24);
        assertThat(report.festivalsInserted()).isEqualTo(14);
    }

    @Test
    void runningTwiceDoesNotDuplicate() {
        importer.importAll(SHEET_DIR);
        ImportReport second = importer.importAll(SHEET_DIR);

        assertThat(second.contestsInserted()).isZero();
        assertThat(second.festivalsInserted()).isZero();
        assertThat(count("SELECT COUNT(*) FROM contest")).isEqualTo(12);
        assertThat(count("SELECT COUNT(*) FROM contest_schedule")).isEqualTo(24);
        assertThat(count("SELECT COUNT(*) FROM category")).isEqualTo(64);
        assertThat(count("SELECT COUNT(*) FROM festival")).isEqualTo(14);
    }

    @Test
    void storesStructuredValuesFromTheRealRows() {
        importer.importAll(SHEET_DIR);

        // K0008: 부산·경남 지역 제한 → 두 행
        assertThat(jdbc.sql("""
                SELECT r.region_code FROM contest_region_restriction r
                JOIN contest c ON c.id = r.contest_id WHERE c.import_key = 'sheet:K0008'
                ORDER BY r.region_code""").query(String.class).list()).containsExactly("26", "48");

        // K0009: 정부·기업 공동 주최
        assertThat(jdbc.sql("""
                SELECT h.host_type FROM contest_host_type h
                JOIN contest c ON c.id = h.contest_id WHERE c.import_key = 'sheet:K0009'
                ORDER BY h.host_type""").query(String.class).list()).containsExactly("COMPANY", "GOV");

        // 모든 공모전의 분야가 분류표와 연결됨(시트 12건 모두 분야 1이 있음)
        assertThat(count("""
                SELECT COUNT(*) FROM contest c
                WHERE NOT EXISTS (SELECT 1 FROM contest_category cc WHERE cc.contest_id = c.id)""")).isZero();

        // 대표 링크는 공모전마다 하나
        assertThat(count("SELECT COUNT(*) FROM contest_link WHERE is_primary = TRUE")).isEqualTo(12);
    }

    @Test
    void matchesSigunguByNameAndReportsWarningsInsteadOfGuessing() {
        ImportReport report = importer.importAll(SHEET_DIR);

        // K0002 "충북 충주"는 시군구 목록(V4)에서 충주시(43130)로 찾는다
        assertThat(jdbc.sql("""
                SELECT r.region_code FROM contest_region_restriction r
                JOIN contest c ON c.id = r.contest_id WHERE c.import_key = 'sheet:K0002'""")
                .query(String.class).list()).containsExactly("43130");
        // 축제 14건 중 시군구를 적은 11건은 모두 코드로 연결된다
        assertThat(count("SELECT COUNT(*) FROM festival WHERE sigungu_name IS NOT NULL AND sigungu_code IS NULL")).isZero();
        assertThat(count("SELECT COUNT(*) FROM festival WHERE sigungu_code IS NOT NULL")).isEqualTo(11);
        // 짐작하지 않는 것은 경고로 남는다
        assertThat(report.warnings()).anySatisfy(w -> assertThat(w).contains("K0006").contains("선착순"));
    }
}
