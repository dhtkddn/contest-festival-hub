package kr.yeollimpyo.importer.publicdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import kr.yeollimpyo.importer.sheet.SheetFormatException;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 전국문화축제표준데이터 파일 가져오기. 견본 파일은 표준 열 이름을 쓴 테스트용 가짜 행이다.
 * 검토 초점: 다시 돌려도 늘지 않음, 값이 바뀌면 갱신, 옛 시도 이름, 일반구, 세종, 주소·날짜 없는 행, EUC-KR 파일.
 */
@SpringBootTest
@Import(IntegrationTestContainers.class)
class PublicFestivalImportIT {

    static final Path SAMPLE = Path.of("src/test/resources/publicdata/festivals-standard-sample.csv");

    @Autowired PublicFestivalImporter importer;
    @Autowired JdbcClient jdbc;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM festival").update();
    }

    Map<String, Object> festival(String name) {
        return jdbc.sql("SELECT * FROM festival WHERE name = ?").param(name).query().singleRow();
    }

    @Test
    void importsRowsWithRegionCodesAndSkipsRowsItCannotPlace() {
        PublicFestivalReport report = importer.importFile(SAMPLE);

        assertThat(report.inserted()).isEqualTo(5);
        assertThat(report.updated()).isZero();
        assertThat(report.skipped()).isEqualTo(2);
        assertThat(report.warnings()).anyMatch(w -> w.contains("주소 없는 축제"))
                .anyMatch(w -> w.contains("날짜 없는 축제"))
                .anyMatch(w -> w.contains("바뀐 자치구 축제") && w.contains("서구"));

        Map<String, Object> light = festival("(테스트) 가나다 빛축제");
        assertThat(light).containsEntry("sido_code", "11").containsEntry("sigungu_code", "11110")
                .containsEntry("source", "PUBLIC_DATA").containsEntry("place", "가나다공원 일원")
                .containsEntry("contact", "02-000-0000").containsEntry("road_address", "서울특별시 종로구 세종대로 1");
        assertThat(light.get("latitude").toString()).startsWith("37.57");
        assertThat(light.get("last_verified_on").toString()).isEqualTo("2026-11-30");
        assertThat(light.get("note")).isNull(); // 축제내용(소개 글)은 옮기지 않는다
        assertThat(jdbc.sql("SELECT url FROM festival_link WHERE festival_id = ?").param(light.get("id"))
                .query(String.class).single()).isEqualTo("https://example.org/ganada");

        // 전라남도 → 전남광주통합특별시(12), 종료일 모름은 null
        Map<String, Object> old = festival("(테스트) 옛이름 축제");
        assertThat(old).containsEntry("sido_code", "12").containsEntry("sigungu_code", "12820");
        assertThat(old.get("end_date")).isNull();
        assertThat(jdbc.sql("SELECT url FROM festival_link WHERE festival_id = ?").param(old.get("id"))
                .query(String.class).single()).isEqualTo("http://www.example.org/old");

        assertThat(festival("(테스트) 일반구 축제")).containsEntry("sigungu_code", "41110");
        assertThat(festival("(테스트) 세종 축제")).containsEntry("sido_code", "36").containsEntry("sigungu_code", "36110");

        Map<String, Object> changed = festival("(테스트) 바뀐 자치구 축제");
        assertThat(changed).containsEntry("sido_code", "28").containsEntry("sigungu_name", "서구");
        assertThat(changed.get("sigungu_code")).isNull();
    }

    @Test
    void runningAgainUpdatesInsteadOfDuplicating(@TempDir Path tmp) throws Exception {
        importer.importFile(SAMPLE);
        String edited = Files.readString(SAMPLE).replace("가나다공원 일원", "가나다공원 잔디마당").replace("2026-12-25", "2026-12-26");
        Path file = tmp.resolve("edited.csv");
        Files.writeString(file, edited);

        PublicFestivalReport second = importer.importFile(file);

        assertThat(second.inserted()).isZero();
        assertThat(second.updated()).isEqualTo(5);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM festival").query(Long.class).single()).isEqualTo(5);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM festival_link").query(Long.class).single()).isEqualTo(2);
        Map<String, Object> light = festival("(테스트) 가나다 빛축제");
        assertThat(light).containsEntry("place", "가나다공원 잔디마당");
        assertThat(light.get("end_date").toString()).isEqualTo("2026-12-26");
    }

    @Test
    void hiddenFestivalStaysHiddenAfterReimport() {
        importer.importFile(SAMPLE);
        jdbc.sql("UPDATE festival SET hidden_at = NOW(6) WHERE name = '(테스트) 세종 축제'").update();

        importer.importFile(SAMPLE);

        assertThat(festival("(테스트) 세종 축제").get("hidden_at")).isNotNull();
    }

    @Test
    void readsEucKrFiles(@TempDir Path tmp) throws Exception {
        Path file = tmp.resolve("euckr.csv");
        Files.write(file, Files.readString(SAMPLE).getBytes(Charset.forName("MS949")));

        assertThat(importer.importFile(file).inserted()).isEqualTo(5);
        assertThat(festival("(테스트) 세종 축제")).containsEntry("place", "호수공원");
    }

    @Test
    void fileWithoutStandardColumnsIsRejectedAndNothingIsWritten(@TempDir Path tmp) throws Exception {
        Path file = tmp.resolve("wrong.csv");
        Files.writeString(file, "이름,시작\n축제,2026-12-20\n", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> importer.importFile(file))
                .isInstanceOf(SheetFormatException.class).hasMessageContaining("축제명");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM festival").query(Long.class).single()).isZero();
    }
}
