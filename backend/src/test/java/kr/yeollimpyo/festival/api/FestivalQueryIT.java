package kr.yeollimpyo.festival.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 축제 조회 API. 기준일은 2026-12-13(KST).
 * 검토 초점: 기간 겹침 경계, 종료일 모름, 숨김, 시군구 모름, 통합된 시도 코드, 잘못된 입력 400.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00"
})
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class FestivalQueryIT {

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM festival").update();
    }

    // ---- 지역 ----

    @Test
    void regionsListSixteenSidoAfterGwangjuJeonnamMerge() {
        JsonNode body = getJson("/api/v1/regions");

        assertThat(body.size()).isEqualTo(16);
        List<String> codes = new ArrayList<>();
        body.forEach(r -> codes.add(r.get("code").asString()));
        assertThat(codes).contains("12").doesNotContain("29", "46");
        JsonNode seoul = body.get(0);
        assertThat(seoul.get("name").asString()).isEqualTo("서울특별시");
        assertThat(seoul.get("shortName").asString()).isEqualTo("서울");
        assertThat(seoul.get("sigungu").size()).isEqualTo(25);
    }

    // ---- 지역별 수 ----

    @Test
    void regionCountsDefaultToOngoingAndUpcomingAndIncludeZeroRegions() {
        festival(f -> f.sido("11").sigungu("11680").dates("2026-12-03", "2026-12-27"));
        festival(f -> f.sido("11").dates("2026-12-20", "2026-12-25"));
        festival(f -> f.sido("44").sigungu("44230").dates("2026-12-11", "2026-12-13")); // 오늘 끝남: 포함
        festival(f -> f.sido("44").dates("2026-12-01", "2026-12-12")); // 어제 끝남: 제외
        festival(f -> f.sido("26").dates("2026-12-12", null)); // 종료일 모름, 시작일 지남: 제외
        festival(f -> f.sido("26").dates("2026-12-20", "2026-12-21").hidden());

        JsonNode body = getJson("/api/v1/festivals/region-counts");

        assertThat(body.get("level").asString()).isEqualTo("SIDO");
        assertThat(body.get("from").asString()).isEqualTo("2026-12-13");
        assertThat(body.get("to").isNull()).isTrue();
        assertThat(body.get("total").asInt()).isEqualTo(3);
        assertThat(body.get("regions").size()).isEqualTo(16);
        assertThat(count(body, "11")).isEqualTo(2);
        assertThat(count(body, "44")).isEqualTo(1);
        assertThat(count(body, "26")).isZero();
    }

    @Test
    void regionCountsUsePeriodOverlap() {
        festival(f -> f.sido("11").dates("2026-12-01", "2026-12-19")); // 끝이 from과 같은 날: 포함
        festival(f -> f.sido("11").dates("2026-12-20", "2027-01-05")); // 시작이 to와 같은 날: 포함
        festival(f -> f.sido("11").dates("2026-12-21", "2026-12-22")); // to 다음 날 시작: 제외
        festival(f -> f.sido("11").dates("2026-12-18", "2026-12-18")); // from 전날 끝: 제외
        festival(f -> f.sido("11").dates("2026-12-19", null)); // 종료일 모름: 시작일 하루

        JsonNode body = getJson("/api/v1/festivals/region-counts?from=2026-12-19&to=2026-12-20");

        assertThat(count(body, "11")).isEqualTo(3);
    }

    @Test
    void regionCountsForOneSidoBreakDownBySigunguAndCountUnknown() {
        festival(f -> f.sido("11").sigungu("11680").dates("2026-12-20", "2026-12-25"));
        festival(f -> f.sido("11").sigungu("11680").dates("2026-12-21", "2026-12-25"));
        festival(f -> f.sido("11").sigungu("11110").dates("2026-12-21", "2026-12-25"));
        festival(f -> f.sido("11").dates("2026-12-21", "2026-12-25")); // 시군구 모름
        festival(f -> f.sido("26").sigungu("26350").dates("2026-12-21", "2026-12-25"));

        JsonNode body = getJson("/api/v1/festivals/region-counts?sido=11");

        assertThat(body.get("level").asString()).isEqualTo("SIGUNGU");
        assertThat(body.get("sido").asString()).isEqualTo("11");
        assertThat(body.get("regions").size()).isEqualTo(25);
        assertThat(count(body, "11680")).isEqualTo(2);
        assertThat(count(body, "11110")).isEqualTo(1);
        assertThat(body.get("unknownCount").asInt()).isEqualTo(1);
        assertThat(body.get("total").asInt()).isEqualTo(4);
    }

    @Test
    void regionCountsAreCacheableByBrowsers() {
        MvcTestResult result = mvc.get().uri("/api/v1/festivals/region-counts").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("max-age=300");
    }

    // ---- 목록 ----

    @Test
    void listIsSortedByStartDateWithStatusAndRegionNames() {
        long later = festival(f -> f.name("나중 축제").sido("44").sigungu("44230").dates("2026-12-20", "2026-12-25"));
        long ongoing = festival(f -> f.name("진행 축제").sido("11").sigungu("11680").place("삼성역 일대")
                .dates("2026-12-03", "2026-12-27"));
        festival(f -> f.sido("11").dates("2026-12-01", "2026-12-12"));

        JsonNode body = getJson("/api/v1/festivals");

        assertThat(ids(body)).containsExactly(ongoing, later);
        assertThat(body.get("totalCount").asInt()).isEqualTo(2);
        JsonNode first = body.get("items").get(0);
        assertThat(first.get("status").asString()).isEqualTo("ONGOING");
        assertThat(first.get("daysUntilStart").isNull()).isTrue();
        assertThat(first.get("sidoName").asString()).isEqualTo("서울");
        assertThat(first.get("sigunguName").asString()).isEqualTo("강남구");
        assertThat(first.get("place").asString()).isEqualTo("삼성역 일대");
        JsonNode second = body.get("items").get(1);
        assertThat(second.get("status").asString()).isEqualTo("UPCOMING");
        assertThat(second.get("daysUntilStart").asInt()).isEqualTo(7);
    }

    @Test
    void listFiltersByRegionAndPeriod() {
        long gangnam = festival(f -> f.sido("11").sigungu("11680").dates("2026-12-20", "2026-12-25"));
        long jongno = festival(f -> f.sido("11").sigungu("11110").dates("2027-01-10", "2027-01-12"));
        festival(f -> f.sido("26").sigungu("26350").dates("2026-12-20", "2026-12-25"));

        assertThat(ids(getJson("/api/v1/festivals?sido=11"))).containsExactly(gangnam, jongno);
        assertThat(ids(getJson("/api/v1/festivals?sido=11&sigungu=11110"))).containsExactly(jongno);
        assertThat(ids(getJson("/api/v1/festivals?sido=11&from=2026-12-01&to=2026-12-31"))).containsExactly(gangnam);
    }

    @Test
    void unmatchedSigunguKeepsOriginalNameInList() {
        long id = festival(f -> f.sido("11").sigunguName("어느구").dates("2026-12-20", "2026-12-25"));

        JsonNode item = getJson("/api/v1/festivals").get("items").get(0);

        assertThat(item.get("id").asLong()).isEqualTo(id);
        assertThat(item.get("sigunguCode").isNull()).isTrue();
        assertThat(item.get("sigunguName").asString()).isEqualTo("어느구");
    }

    @Test
    void cursorWalksSameStartDateWithoutDuplicatesOrGaps() {
        List<Long> all = new ArrayList<>();
        for (int i = 0; i < 5; i++) all.add(festival(f -> f.sido("11").dates("2026-12-20", "2026-12-25")));
        all.add(festival(f -> f.sido("11").dates("2026-12-21", null)));

        List<Long> seen = new ArrayList<>();
        String cursor = null;
        for (int guard = 0; guard < 10; guard++) {
            JsonNode page = getJson("/api/v1/festivals?size=2" + (cursor == null ? "" : "&cursor=" + cursor));
            seen.addAll(ids(page));
            if (page.get("nextCursor").isNull()) break;
            cursor = page.get("nextCursor").asString();
        }

        assertThat(seen).containsExactlyElementsOf(all);
    }

    // ---- 내 주변 ----

    @Test
    void nearbyReturnsFestivalsWithinRadiusNearestFirstAndSkipsThoseWithoutCoordinates() {
        long cityHall = festival(f -> f.sido("11").coords(37.5663, 126.9779).dates("2026-12-20", "2026-12-25"));
        long gangnam = festival(f -> f.sido("11").coords(37.4979, 127.0276).dates("2026-12-20", "2026-12-25"));
        festival(f -> f.sido("26").coords(35.1796, 129.0756).dates("2026-12-20", "2026-12-25")); // 부산
        festival(f -> f.sido("11").dates("2026-12-20", "2026-12-25")); // 좌표 없음
        festival(f -> f.sido("11").coords(37.5665, 126.9780).dates("2026-12-01", "2026-12-02")); // 끝남

        JsonNode body = getJson("/api/v1/festivals/nearby?lat=37.5665&lng=126.9780&radiusKm=20");

        assertThat(ids(body)).containsExactly(cityHall, gangnam);
        assertThat(body.get("items").get(0).get("distanceKm").asDouble()).isLessThan(0.1);
        assertThat(body.get("items").get(1).get("distanceKm").asDouble()).isBetween(8.0, 10.0);
    }

    // ---- 상세 ----

    @Test
    void detailShowsKnownValuesAndLeavesUnknownAsNull() {
        long id = festival(f -> f.name("청계천의 빛").sido("11").sigungu("11140").place("청계광장")
                .dates("2026-12-11", "2026-12-31"));
        jdbc.sql("INSERT INTO festival_link (festival_id, url, kind, is_primary) VALUES (?, 'https://example.org/f', 'OFFICIAL', TRUE)")
                .param(id).update();

        JsonNode body = getJson("/api/v1/festivals/" + id);

        assertThat(body.get("name").asString()).isEqualTo("청계천의 빛");
        assertThat(body.get("status").asString()).isEqualTo("ONGOING");
        assertThat(body.get("sidoName").asString()).isEqualTo("서울");
        assertThat(body.get("sigunguName").asString()).isEqualTo("중구");
        assertThat(body.get("openingHours").isNull()).isTrue();
        assertThat(body.get("fee").isNull()).isTrue();
        assertThat(body.get("latitude").isNull()).isTrue();
        assertThat(body.get("links").get(0).get("kind").asString()).isEqualTo("OFFICIAL");
        assertThat(body.get("links").get(0).get("primary").asBoolean()).isTrue();
    }

    @Test
    void endedFestivalDetailIsVisibleButHiddenOrMissingIs404() {
        long ended = festival(f -> f.sido("11").dates("2026-12-01", "2026-12-02"));
        long hidden = festival(f -> f.sido("11").dates("2026-12-20", "2026-12-25").hidden());

        assertThat(getJson("/api/v1/festivals/" + ended).get("status").asString()).isEqualTo("ENDED");
        assertThat(mvc.get().uri("/api/v1/festivals/" + hidden)).hasStatus(404).hasContentType("application/problem+json");
        assertThat(mvc.get().uri("/api/v1/festivals/999999")).hasStatus(404);
    }

    // ---- 잘못된 입력 ----

    @Test
    void badInputReturnsProblemDetails400() {
        for (String uri : List.of(
                "/api/v1/festivals?from=2026-12-20&to=2026-12-19",
                "/api/v1/festivals?from=12-20",
                "/api/v1/festivals?sido=99",
                "/api/v1/festivals?sido=11&sigungu=26350",
                "/api/v1/festivals?sigungu=11680",
                "/api/v1/festivals?size=0",
                "/api/v1/festivals?size=51",
                "/api/v1/festivals?cursor=zzz",
                "/api/v1/festivals/region-counts?sido=99",
                "/api/v1/festivals/region-counts?from=2026-12-20&to=2026-12-19",
                "/api/v1/festivals/nearby?lat=91&lng=127",
                "/api/v1/festivals/nearby?lat=37.5&lng=181",
                "/api/v1/festivals/nearby?lat=37.5&lng=127&radiusKm=0",
                "/api/v1/festivals/nearby?lat=37.5&lng=127&radiusKm=101",
                "/api/v1/festivals/nearby?lat=37.5")) {
            assertThat(mvc.get().uri(uri))
                    .as(uri)
                    .hasStatus(400)
                    .hasContentType("application/problem+json");
        }
    }

    // ---- 도우미 ----

    private JsonNode getJson(String uri) {
        MvcTestResult result = mvc.get().uri(uri).exchange();
        assertThat(result).as(uri).hasStatusOk();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private static int count(JsonNode body, String code) {
        for (JsonNode r : body.get("regions")) {
            if (r.get("code").asString().equals(code)) return r.get("count").asInt();
        }
        throw new AssertionError("지역 없음: " + code);
    }

    private static List<Long> ids(JsonNode body) {
        List<Long> ids = new ArrayList<>();
        body.get("items").forEach(it -> ids.add(it.get("id").asLong()));
        return ids;
    }

    private long festival(java.util.function.Consumer<FestivalRow> spec) {
        FestivalRow row = new FestivalRow();
        spec.accept(row);
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO festival (name, sido_code, sigungu_code, sigungu_name, place, latitude, longitude,
                    start_date, end_date, source, hidden_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ADMIN', ?)""")
                .params(row.name, row.sido, row.sigungu, row.sigunguName, row.place, row.lat, row.lng,
                        row.start, row.end, row.hidden ? "2026-12-01 00:00:00" : null)
                .update(keys);
        return keys.getKey().longValue();
    }

    static final class FestivalRow {
        String name = "테스트 축제";
        String sido;
        String sigungu;
        String sigunguName;
        String place;
        Double lat;
        Double lng;
        String start;
        String end;
        boolean hidden;

        FestivalRow name(String v) { name = v; return this; }
        FestivalRow sido(String v) { sido = v; return this; }
        FestivalRow sigungu(String v) { sigungu = v; return this; }
        FestivalRow sigunguName(String v) { sigunguName = v; return this; }
        FestivalRow place(String v) { place = v; return this; }
        FestivalRow coords(double la, double lo) { lat = la; lng = lo; return this; }
        FestivalRow dates(String s, String e) { start = s; end = e; return this; }
        FestivalRow hidden() { hidden = true; return this; }
    }
}
