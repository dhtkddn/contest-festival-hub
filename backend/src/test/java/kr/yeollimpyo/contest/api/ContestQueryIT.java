package kr.yeollimpyo.contest.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 공모전 조회 API. 기준 시각은 2026-12-13 09:00(KST)으로 고정한다.
 * 검토 초점: 같은 마감일 사이 커서, 필터 조합, 숨김, 잘못된 입력 400, 목록 쿼리 수.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class ContestQueryIT {

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired SessionFactory sessionFactory;

    long art;
    long artDrawing;
    long science;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM contest").update();
        jdbc.sql("DELETE FROM category WHERE parent_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM category").update();
        art = category(null, "미술", 1);
        artDrawing = category(art, "회화", 1);
        science = category(null, "과학", 2);
    }

    // ---- 계산 열(V9) ----

    @Test
    void theClosingTimeColumnFollowsTheSameRuleAsContestPeriod() {
        contest(c -> c.end("2026-12-20"));                    // 시각 없음: 다음 날 00:00
        contest(c -> c.end("2026-12-31"));                    // 해를 넘김
        contest(c -> c.end("2026-12-20").endTime("12:00"));
        contest(c -> c.end("2026-12-20").endTime("23:59:59"));
        contest(c -> c.end("2027-02-28").endTime("00:00"));

        record Row(java.time.LocalDate date, java.time.LocalTime time, java.time.LocalDateTime closesAt) {}
        var rows = jdbc.sql("SELECT apply_end_date, apply_end_time, apply_closes_at FROM contest")
                .query((rs, n) -> new Row(rs.getObject(1, java.time.LocalDate.class),
                        rs.getObject(2, java.time.LocalTime.class), rs.getObject(3, java.time.LocalDateTime.class)))
                .list();

        assertThat(rows).hasSize(5).allSatisfy(r -> assertThat(r.closesAt())
                .isEqualTo(new kr.yeollimpyo.contest.domain.ContestPeriod(null, r.date(), r.time()).closesAt()));
    }

    // ---- 목록 기본 ----

    @Test
    void defaultListShowsOpenAndUpcomingSortedByDeadlineAndHidesClosedAndHidden() {
        long open = contest(c -> c.end("2026-12-20"));
        long upcoming = contest(c -> c.start("2026-12-15T00:00").end("2026-12-31"));
        contest(c -> c.end("2026-12-12"));
        contest(c -> c.end("2026-12-25").hidden());

        JsonNode body = getJson("/api/v1/contests");

        assertThat(ids(body)).containsExactly(open, upcoming);
        assertThat(body.get("totalCount").asInt()).isEqualTo(2);
        assertThat(body.get("nextCursor").isNull()).isTrue();
        JsonNode first = body.get("items").get(0);
        assertThat(first.get("status").asString()).isEqualTo("OPEN");
        assertThat(first.get("dDay").asInt()).isEqualTo(7);
        assertThat(body.get("items").get(1).get("status").asString()).isEqualTo("UPCOMING");
    }

    @Test
    void sameDayDeadlineUsesTimeOfDay() {
        contest(c -> c.end("2026-12-13").endTime("08:59"));
        long laterToday = contest(c -> c.end("2026-12-13").endTime("18:00"));
        long allDayToday = contest(c -> c.end("2026-12-13"));

        JsonNode body = getJson("/api/v1/contests");

        assertThat(ids(body)).containsExactly(laterToday, allDayToday);
        assertThat(body.get("items").get(0).get("dDay").asInt()).isZero();
    }

    @Test
    void statusFilterSelectsOnlyUpcoming() {
        contest(c -> c.end("2026-12-20"));
        long upcoming = contest(c -> c.start("2026-12-14T10:00").end("2026-12-31"));

        assertThat(ids(getJson("/api/v1/contests?status=upcoming"))).containsExactly(upcoming);
    }

    // ---- 커서 ----

    @Test
    void deadlineCursorWalksTiesWithoutDuplicatesOrGaps() {
        List<Long> all = new ArrayList<>();
        for (int i = 0; i < 5; i++) all.add(contest(c -> c.end("2026-12-20")));
        long withTime = contest(c -> c.end("2026-12-20").endTime("12:00"));

        List<Long> seen = walk("/api/v1/contests?size=2", 2);

        assertThat(seen).first().isEqualTo(withTime); // 같은 날이면 마감 시각이 이른 것 먼저
        assertThat(seen).hasSize(6).doesNotHaveDuplicates().containsAll(all);
    }

    @Test
    void prizeSortPutsUnknownPrizeLastAcrossPages() {
        long p100 = contest(c -> c.end("2026-12-20").prize(100L));
        long none1 = contest(c -> c.end("2026-12-20"));
        long p300 = contest(c -> c.end("2026-12-21").prize(300L));
        long none2 = contest(c -> c.end("2026-12-22"));
        long p200 = contest(c -> c.end("2026-12-23").prize(200L));

        List<Long> seen = walk("/api/v1/contests?sort=prize&size=2", 2);

        assertThat(seen).containsExactly(p300, p200, p100, none2, none1);
    }

    @Test
    void latestSortShowsNewestRegistrationFirst() {
        long old = contest(c -> c.end("2026-12-20").createdAt("2026-12-01T10:00"));
        long recent = contest(c -> c.end("2026-12-21").createdAt("2026-12-10T10:00"));

        assertThat(ids(getJson("/api/v1/contests?sort=latest"))).containsExactly(recent, old);
    }

    // ---- 필터 ----

    @Test
    void filtersCombineWithAnd() {
        long match = contest(c -> c.end("2026-12-20").levels("HIGH", "MIDDLE").categories(artDrawing)
                .participation("TEAM").hostTypes("GOV").mode("ONLINE"));
        contest(c -> c.end("2026-12-20").levels("UNIVERSITY").categories(artDrawing)
                .participation("TEAM").hostTypes("GOV").mode("ONLINE"));
        contest(c -> c.end("2026-12-20").levels("HIGH").categories(science)
                .participation("TEAM").hostTypes("GOV").mode("ONLINE"));
        contest(c -> c.end("2026-12-20").levels("HIGH").categories(artDrawing)
                .participation("TEAM").hostTypes("GOV").mode("ONLINE").regions("11"));

        // 대분류(미술)로 걸면 소분류(회화)도 포함
        JsonNode body = getJson("/api/v1/contests?level=HIGH&category=" + art
                + "&participation=TEAM&hostType=GOV&mode=ONLINE&noRegionLimit=true");

        assertThat(ids(body)).containsExactly(match);
        assertThat(body.get("totalCount").asInt()).isEqualTo(1);
        JsonNode item = body.get("items").get(0);
        assertThat(item.get("targets").toString()).contains("HIGH", "MIDDLE");
        assertThat(item.get("categories").get(0).get("name").asString()).isEqualTo("회화");
    }

    @Test
    void ageFilterKeepsContestsWhoseRangeContainsAgeOrIsUnknown() {
        long teen = contest(c -> c.end("2026-12-20").age(13, 19));
        contest(c -> c.end("2026-12-20").age(20, null));
        long unknown = contest(c -> c.end("2026-12-21"));

        assertThat(ids(getJson("/api/v1/contests?age=16"))).containsExactly(teen, unknown);
    }

    @Test
    void searchMatchesTitleOrHostAndTreatsWildcardsLiterally() {
        long byTitle = contest(c -> c.end("2026-12-20").title("청소년 과학 탐구대회"));
        long byHost = contest(c -> c.end("2026-12-21").host("국립과학관"));
        contest(c -> c.end("2026-12-22").title("미술 대회"));
        long percent = contest(c -> c.end("2026-12-23").title("참여율 100% 도전"));

        assertThat(ids(getJson("/api/v1/contests?q=과학"))).containsExactly(byTitle, byHost);
        assertThat(ids(getJson("/api/v1/contests?q={q}", "100%"))).containsExactly(percent);
        assertThat(ids(getJson("/api/v1/contests?q={q}", "%"))).containsExactly(percent);
    }

    // ---- 잘못된 입력 ----

    @Test
    void badInputReturnsProblemDetails400() {
        for (String uri : List.of(
                "/api/v1/contests?cursor=not-a-cursor",
                "/api/v1/contests?size=0",
                "/api/v1/contests?size=51",
                "/api/v1/contests?level=KINDERGARTEN",
                "/api/v1/contests?sort=random",
                "/api/v1/contests?age=-1")) {
            assertThat(mvc.get().uri(uri))
                    .as(uri)
                    .hasStatus(400)
                    .hasContentType("application/problem+json");
        }
    }

    @Test
    void cursorFromAnotherSortIsRejected() {
        contest(c -> c.end("2026-12-20"));
        contest(c -> c.end("2026-12-21"));
        String cursor = getJson("/api/v1/contests?size=1").get("nextCursor").asString();

        assertThat(mvc.get().uri("/api/v1/contests?sort=prize&cursor=" + cursor)).hasStatus(400);
    }

    // ---- 쿼리 수 ----

    @Test
    void listQueryCountDoesNotGrowWithPageSize() {
        for (int i = 0; i < 20; i++) {
            contest(c -> c.end("2026-12-20").levels("HIGH").categories(artDrawing)
                    .participation("TEAM").hostTypes("GOV"));
        }
        Statistics stats = sessionFactory.getStatistics();
        stats.clear();

        getJson("/api/v1/contests?size=20");

        // 목록 1 + 전체 수 1 + 딸린 표 묶음 4(대상, 분야, 참가 형태, 주최 유형)
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(6);
    }

    // ---- 상세 ----

    @Test
    void detailIncludesSchedulesLinksAndComputedStatus() {
        long id = contest(c -> c.end("2026-12-13").endTime("18:00").levels("HIGH").categories(artDrawing)
                .eligibility("고등학생 누구나"));
        jdbc.sql("""
                INSERT INTO contest_schedule (contest_id, kind, label, start_date, end_date, method, place, sort_order)
                VALUES (?, 'FINAL', '본선', '2027-01-10', '2027-01-10', 'OFFLINE', '서울', 2),
                       (?, 'APPLY', '접수', '2026-12-01', '2026-12-13', 'ONLINE', NULL, 1)
                """).params(id, id).update();
        jdbc.sql("INSERT INTO contest_link (contest_id, url, kind, is_primary) VALUES (?, 'https://example.org/apply', 'OFFICIAL_APPLY', TRUE)")
                .param(id).update();

        JsonNode body = getJson("/api/v1/contests/" + id);

        assertThat(body.get("status").asString()).isEqualTo("OPEN");
        assertThat(body.get("dDay").asInt()).isZero();
        assertThat(body.get("applyEndTime").asString()).isEqualTo("18:00:00");
        assertThat(body.get("eligibilityRaw").asString()).isEqualTo("고등학생 누구나");
        assertThat(body.get("schedules").get(0).get("label").asString()).isEqualTo("접수");
        assertThat(body.get("schedules").get(1).get("place").asString()).isEqualTo("서울");
        assertThat(body.get("links").get(0).get("kind").asString()).isEqualTo("OFFICIAL_APPLY");
        assertThat(body.get("links").get(0).get("primary").asBoolean()).isTrue();
        assertThat(body.get("categories").get(0).get("parentName").asString()).isEqualTo("미술");
    }

    @Test
    void closedContestDetailIsStillVisible() {
        long id = contest(c -> c.end("2026-12-01"));

        assertThat(getJson("/api/v1/contests/" + id).get("status").asString()).isEqualTo("CLOSED");
    }

    @Test
    void hiddenOrMissingContestIs404() {
        long hidden = contest(c -> c.end("2026-12-20").hidden());

        assertThat(mvc.get().uri("/api/v1/contests/" + hidden)).hasStatus(404).hasContentType("application/problem+json");
        assertThat(mvc.get().uri("/api/v1/contests/999999")).hasStatus(404);
    }

    // ---- 지난 공모전, 공고 달력 ----

    @Test
    void pastListShowsOnlyClosedMostRecentFirstAcrossPages() {
        long old = contest(c -> c.end("2026-11-01"));
        long yesterday = contest(c -> c.end("2026-12-12"));
        long thisMorning = contest(c -> c.end("2026-12-13").endTime("08:59"));
        contest(c -> c.end("2026-12-13").endTime("18:00")); // 아직 접수 중
        contest(c -> c.end("2026-12-10").hidden());

        List<Long> seen = walk("/api/v1/contests/past?size=2", 2);

        assertThat(seen).containsExactly(thisMorning, yesterday, old);
        JsonNode first = getJson("/api/v1/contests/past").get("items").get(0);
        assertThat(first.get("status").asString()).isEqualTo("CLOSED");
    }

    @Test
    void sortNameClosedIsNotSelectableOnTheMainList() {
        assertThat(mvc.get().uri("/api/v1/contests?sort=closed")).hasStatus(400);
    }

    @Test
    void calendarShowsContestsEndingInThatMonthIncludingClosedOnes() {
        long closed = contest(c -> c.end("2026-12-01"));
        long open = contest(c -> c.end("2026-12-31").levels("HIGH"));
        contest(c -> c.end("2027-01-01"));
        contest(c -> c.end("2026-11-30"));
        contest(c -> c.end("2026-12-20").hidden());

        JsonNode body = getJson("/api/v1/contests/calendar?month=2026-12");

        assertThat(body.get("month").asString()).isEqualTo("2026-12");
        assertThat(ids(body)).containsExactly(closed, open);
        assertThat(body.get("items").get(0).get("status").asString()).isEqualTo("CLOSED");
        assertThat(ids(getJson("/api/v1/contests/calendar?month=2026-12&level=HIGH"))).containsExactly(open);
        assertThat(mvc.get().uri("/api/v1/contests/calendar?month=2026-13")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/contests/calendar")).hasStatus(400);
    }

    // ---- 분야 ----

    @Test
    void categoriesComeAsTree() {
        JsonNode body = getJson("/api/v1/categories");

        assertThat(body.get(0).get("name").asString()).isEqualTo("미술");
        assertThat(body.get(0).get("children").get(0).get("name").asString()).isEqualTo("회화");
        assertThat(body.get(1).get("name").asString()).isEqualTo("과학");
        assertThat(body.get(1).get("children").isEmpty()).isTrue();
    }

    // ---- 도우미 ----

    /** uri는 템플릿이다. %가 든 값은 {변수}로 넘겨야 한 번만 인코딩된다. */
    private JsonNode getJson(String uri, Object... vars) {
        MvcTestResult result = mvc.get().uri(uri, vars).exchange();
        assertThat(result).as(uri).hasStatusOk();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private List<Long> walk(String uri, int pageSize) {
        List<Long> seen = new ArrayList<>();
        String cursor = null;
        for (int guard = 0; guard < 20; guard++) {
            JsonNode page = getJson(cursor == null ? uri : uri + "&cursor=" + cursor);
            assertThat(page.get("items").size()).isLessThanOrEqualTo(pageSize);
            seen.addAll(ids(page));
            if (page.get("nextCursor").isNull()) return seen;
            cursor = page.get("nextCursor").asString();
        }
        throw new AssertionError("커서가 끝나지 않음");
    }

    private static List<Long> ids(JsonNode body) {
        List<Long> ids = new ArrayList<>();
        body.get("items").forEach(it -> ids.add(it.get("id").asLong()));
        return ids;
    }

    private long category(Long parentId, String name, int order) {
        jdbc.sql("INSERT INTO category (parent_id, name, sort_order) VALUES (?, ?, ?)")
                .params(parentId, name, order).update();
        return jdbc.sql("SELECT id FROM category WHERE name = ?").param(name).query(Long.class).single();
    }

    private long contest(java.util.function.Consumer<ContestRow> spec) {
        ContestRow row = new ContestRow();
        spec.accept(row);
        return row.insert(jdbc);
    }

    static final class ContestRow {
        String title = "테스트 공모전";
        String host = "테스트 주최";
        String start;
        String end;
        String endTime;
        Long prize;
        String createdAt = "2026-12-01T00:00";
        boolean hidden;
        String mode;
        Integer ageMin;
        Integer ageMax;
        String eligibility;
        List<String> levels = List.of();
        List<Long> categories = List.of();
        List<String> participation = List.of();
        List<String> hostTypes = List.of();
        List<String> regions = List.of();

        ContestRow title(String v) { title = v; return this; }
        ContestRow host(String v) { host = v; return this; }
        ContestRow start(String v) { start = v; return this; }
        ContestRow end(String v) { end = v; return this; }
        ContestRow endTime(String v) { endTime = v; return this; }
        ContestRow prize(Long v) { prize = v; return this; }
        ContestRow createdAt(String v) { createdAt = v; return this; }
        ContestRow hidden() { hidden = true; return this; }
        ContestRow mode(String v) { mode = v; return this; }
        ContestRow age(Integer min, Integer max) { ageMin = min; ageMax = max; return this; }
        ContestRow eligibility(String v) { eligibility = v; return this; }
        ContestRow levels(String... v) { levels = List.of(v); return this; }
        ContestRow categories(Long... v) { categories = List.of(v); return this; }
        ContestRow participation(String... v) { participation = List.of(v); return this; }
        ContestRow hostTypes(String... v) { hostTypes = List.of(v); return this; }
        ContestRow regions(String... v) { regions = List.of(v); return this; }

        private Map<String, Object> params() {
            var p = new java.util.HashMap<String, Object>();
            p.put("title", title);
            p.put("host", host);
            p.put("start", start);
            p.put("end", end);
            p.put("endTime", endTime);
            p.put("prize", prize);
            p.put("createdAt", createdAt);
            p.put("hiddenAt", hidden ? "2026-12-02T00:00" : null);
            p.put("mode", mode);
            p.put("ageMin", ageMin);
            p.put("ageMax", ageMax);
            p.put("eligibility", eligibility);
            return p;
        }

        long insert(JdbcClient jdbc) {
            var keys = new org.springframework.jdbc.support.GeneratedKeyHolder();
            jdbc.sql("""
                    INSERT INTO contest (title, host_name, apply_start, apply_end_date, apply_end_time,
                        total_prize_krw, created_at, hidden_at, progress_mode, age_min, age_max, eligibility_raw)
                    VALUES (:title, :host, :start, :end, :endTime, :prize, :createdAt,
                        :hiddenAt, :mode, :ageMin, :ageMax, :eligibility)
                    """)
                    .params(params())
                    .update(keys);
            long id = keys.getKey().longValue();
            levels.forEach(v -> jdbc.sql("INSERT INTO contest_target VALUES (?, ?)").params(id, v).update());
            categories.forEach(v -> jdbc.sql("INSERT INTO contest_category VALUES (?, ?)").params(id, v).update());
            participation.forEach(v -> jdbc.sql("INSERT INTO contest_participation VALUES (?, ?)").params(id, v).update());
            hostTypes.forEach(v -> jdbc.sql("INSERT INTO contest_host_type VALUES (?, ?)").params(id, v).update());
            regions.forEach(v -> jdbc.sql("INSERT INTO contest_region_restriction VALUES (?, ?)").params(id, v).update());
            return id;
        }
    }
}
