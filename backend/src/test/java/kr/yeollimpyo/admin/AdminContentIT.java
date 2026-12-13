package kr.yeollimpyo.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.admin.application.AdminAuthService;
import kr.yeollimpyo.support.AdminFixture;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 관리자의 등록·수정·숨김, CSV 일괄 등록, 의견함.
 * 검토 초점: 등록한 것이 공개 조회에 그대로 나옴, 숨기면 공개에서 사라짐, 모든 변경에 작업 기록,
 * 링크에 javascript: 같은 주소 거절, CSV는 한 행이라도 틀리면 아무것도 안 넣음.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00"
})
@AutoConfigureMockMvc
@Import(IntegrationTestContainers.class)
class AdminContentIT {

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired StringRedisTemplate redis;
    @Autowired AdminAuthService auth;
    @Autowired Clock clock;
    AdminFixture admin;
    String bearer;
    long categoryId;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM admin_audit_log").update();
        jdbc.sql("DELETE FROM admin_user").update();
        jdbc.sql("DELETE FROM contest").update();
        jdbc.sql("DELETE FROM festival").update();
        jdbc.sql("DELETE FROM feedback").update();
        jdbc.sql("DELETE FROM usage_event").update();
        jdbc.sql("DELETE FROM category WHERE parent_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM category").update();
        jdbc.sql("INSERT INTO category (parent_id, code, name, sort_order) VALUES (NULL, 'T1', '시험 대분류', 1)").update();
        long parent = jdbc.sql("SELECT id FROM category WHERE code = 'T1'").query(Long.class).single();
        jdbc.sql("INSERT INTO category (parent_id, code, name, sort_order) VALUES (?, 'T101', 'AI·머신러닝', 1)").param(parent).update();
        categoryId = jdbc.sql("SELECT id FROM category WHERE code = 'T101'").query(Long.class).single();
        redis.execute((RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
        admin = new AdminFixture(mvc, json, auth, clock);
        bearer = admin.bearer();
    }

    Map<String, Object> contest(String title) {
        Map<String, Object> c = new HashMap<>();
        c.put("title", title);
        c.put("hostName", "시험 주최");
        c.put("applyStart", "2026-12-01");
        c.put("applyEndDate", "2026-12-20");
        c.put("applyEndTime", "18:00:00");
        c.put("firstCome", false);
        c.put("categoryIds", List.of(categoryId));
        c.put("targets", List.of("HIGH", "UNIVERSITY"));
        c.put("participation", List.of("INDIVIDUAL"));
        c.put("hostTypes", List.of("PUBLIC"));
        c.put("progressMode", "ONLINE");
        c.put("regionCodes", List.of());
        c.put("affiliationRestricted", false);
        c.put("totalPrizeKrw", 3000000);
        c.put("links", List.of(Map.of("url", "https://example.org/apply", "kind", "OFFICIAL_APPLY", "primary", true)));
        c.put("schedules", List.of(Map.of("kind", "ANNOUNCE", "label", "결과 발표", "startDate", "2026-12-30")));
        return c;
    }

    Map<String, Object> festival(String name) {
        String sido = jdbc.sql("SELECT code FROM region WHERE parent_code IS NULL ORDER BY code LIMIT 1").query(String.class).single();
        Map<String, Object> f = new HashMap<>();
        f.put("name", name);
        f.put("sidoCode", sido);
        f.put("startDate", "2026-12-24");
        f.put("endDate", "2026-12-25");
        f.put("links", List.of());
        return f;
    }

    @Test
    void aRegisteredContestShowsUpInPublicListsAndCanBeEdited() {
        MvcTestResult created = send("POST", "/api/v1/admin/contests", contest("관리자가 넣은 공모전"));
        assertThat(created).hasStatus(201);
        long id = admin.body(created).get("id").asLong();

        JsonNode detail = admin.body(mvc.get().uri("/api/v1/contests/" + id).exchange());
        assertThat(detail.get("title").asString()).isEqualTo("관리자가 넣은 공모전");
        assertThat(detail.get("schedules")).hasSize(1);
        assertThat(detail.get("links").get(0).get("url").asString()).isEqualTo("https://example.org/apply");
        assertThat(detail.get("isSample").asBoolean()).isFalse();

        Map<String, Object> edited = contest("이름을 고친 공모전");
        edited.put("schedules", List.of());
        edited.put("totalPrizeKrw", null);
        assertThat(send("PUT", "/api/v1/admin/contests/" + id, edited)).hasStatus(204);

        JsonNode after = admin.body(mvc.get().uri("/api/v1/contests/" + id).exchange());
        assertThat(after.get("title").asString()).isEqualTo("이름을 고친 공모전");
        assertThat(after.get("schedules")).isEmpty();
        assertThat(after.get("totalPrizeKrw").isNull()).as("모르는 값은 비운 채로").isTrue();

        JsonNode form = admin.body(get("/api/v1/admin/contests/" + id));
        assertThat(form.get("categoryIds").get(0).asLong()).isEqualTo(categoryId);
        assertThat(form.get("targets")).hasSize(2);

        assertThat(jdbc.sql("SELECT action FROM admin_audit_log ORDER BY id").query(String.class).list())
                .containsExactly("CREATE", "UPDATE");
        assertThat(jdbc.sql("SELECT created_by FROM contest WHERE id = ?").param(id).query(String.class).single()).startsWith("admin:");
    }

    @Test
    void hidingRemovesItFromPublicViewsButNotFromTheAdminList() {
        long id = admin.body(send("POST", "/api/v1/admin/contests", contest("숨길 공모전"))).get("id").asLong();
        long festivalId = admin.body(send("POST", "/api/v1/admin/festivals", festival("숨길 축제"))).get("id").asLong();
        assertThat(mvc.get().uri("/api/v1/festivals/" + festivalId).exchange()).hasStatusOk();

        assertThat(send("POST", "/api/v1/admin/contests/" + id + "/hide", null)).hasStatus(204);
        assertThat(send("POST", "/api/v1/admin/contests/" + id + "/hide", null)).as("다시 보내도 같다").hasStatus(204);
        assertThat(send("POST", "/api/v1/admin/festivals/" + festivalId + "/hide", null)).hasStatus(204);

        assertThat(mvc.get().uri("/api/v1/contests/" + id).exchange()).hasStatus(404);
        assertThat(mvc.get().uri("/api/v1/festivals/" + festivalId).exchange()).hasStatus(404);
        JsonNode list = admin.body(get("/api/v1/admin/contests?q=숨길"));
        assertThat(list.get("total").asLong()).isEqualTo(1);
        assertThat(list.get("items").get(0).get("hidden").asBoolean()).isTrue();

        assertThat(send("DELETE", "/api/v1/admin/contests/" + id + "/hide", null)).hasStatus(204);
        assertThat(mvc.get().uri("/api/v1/contests/" + id).exchange()).hasStatusOk();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM admin_audit_log WHERE action IN ('HIDE', 'UNHIDE')").query(Long.class).single())
                .as("같은 요청 반복은 기록을 늘리지 않는다").isEqualTo(3);
        assertThat(send("POST", "/api/v1/admin/contests/999999/hide", null)).hasStatus(404);
    }

    @Test
    void badInputIsRefusedAndNothingIsStored() {
        Map<String, Object> script = contest("나쁜 링크");
        script.put("links", List.of(Map.of("url", "javascript:alert(1)", "kind", "OTHER", "primary", false)));
        assertThat(send("POST", "/api/v1/admin/contests", script)).hasStatus(400);

        Map<String, Object> backwards = contest("날짜가 거꾸로");
        backwards.put("applyStart", "2026-12-25");
        assertThat(send("POST", "/api/v1/admin/contests", backwards)).hasStatus(400);

        Map<String, Object> noTitle = contest(" ");
        assertThat(send("POST", "/api/v1/admin/contests", noTitle)).hasStatus(400);

        Map<String, Object> unknownCategory = contest("없는 분야");
        unknownCategory.put("categoryIds", List.of(987654));
        assertThat(send("POST", "/api/v1/admin/contests", unknownCategory)).hasStatus(400);

        Map<String, Object> wrongRegion = festival("없는 지역");
        wrongRegion.put("sidoCode", "99");
        assertThat(send("POST", "/api/v1/admin/festivals", wrongRegion)).hasStatus(400);

        Map<String, Object> halfCoordinate = festival("좌표 반쪽");
        halfCoordinate.put("latitude", 37.5);
        assertThat(send("POST", "/api/v1/admin/festivals", halfCoordinate)).hasStatus(400);

        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM festival").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM admin_audit_log").query(Long.class).single()).isZero();
    }

    @Test
    void contestCsvIsCheckedFirstAndAppliedOnlyWhenEveryRowIsReadable() throws Exception {
        String csv = Files.readString(Path.of("../data/initial/contests.csv"), StandardCharsets.UTF_8);

        JsonNode preview = admin.body(csv("/api/v1/admin/imports/contests?dryRun=true", csv.getBytes(StandardCharsets.UTF_8)));
        assertThat(preview.get("total").asInt()).isEqualTo(12);
        assertThat(preview.get("added").asInt()).isEqualTo(12);
        assertThat(preview.get("applied").asBoolean()).isFalse();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest").query(Long.class).single()).as("미리보기는 넣지 않는다").isZero();

        // 마감일을 읽을 수 없는 행 하나를 섞으면 전체를 넣지 않는다
        String[] lines = csv.split("\n");
        String broken = csv + lines[1].replaceFirst("K0001", "K9999").replaceFirst("2026-12-14", "마감 미정") + "\n";
        JsonNode refused = admin.body(csv("/api/v1/admin/imports/contests?dryRun=false", broken.getBytes(StandardCharsets.UTF_8)));
        assertThat(refused.get("errors")).isNotEmpty();
        assertThat(refused.get("applied").asBoolean()).isFalse();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest").query(Long.class).single()).isZero();

        // 신청 링크가 http·https가 아닌 행도 같은 이유로 전체를 넣지 않는다(화면 등록과 같은 규칙)
        String script = csv + lines[1].replaceFirst("K0001", "K9998").replaceFirst("https?://[^,\"]+", "javascript:alert(1)") + "\n";
        JsonNode scripted = admin.body(csv("/api/v1/admin/imports/contests?dryRun=false", script.getBytes(StandardCharsets.UTF_8)));
        assertThat(scripted.get("errors").toString()).contains("http://");
        assertThat(scripted.get("applied").asBoolean()).isFalse();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest").query(Long.class).single()).isZero();

        JsonNode applied = admin.body(csv("/api/v1/admin/imports/contests?dryRun=false", csv.getBytes(StandardCharsets.UTF_8)));
        assertThat(applied.get("applied").asBoolean()).isTrue();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest").query(Long.class).single()).isEqualTo(12);

        JsonNode again = admin.body(csv("/api/v1/admin/imports/contests?dryRun=false", csv.getBytes(StandardCharsets.UTF_8)));
        assertThat(again.get("added").asInt()).as("다시 올려도 겹치지 않는다").isZero();
        assertThat(again.get("existing").asInt()).isEqualTo(12);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM contest").query(Long.class).single()).isEqualTo(12);

        assertThat(csv("/api/v1/admin/imports/contests", "이름,값\n가,나\n".getBytes(StandardCharsets.UTF_8)))
                .hasStatusOk().bodyText().contains("공모전 CSV가 아닙니다");
        assertThat(csv("/api/v1/admin/imports/contests", new byte[1024 * 1024 + 1])).hasStatus(400);
        assertThat(csv("/api/v1/admin/imports/festivals", "이름,값\n가,나\n".getBytes(StandardCharsets.UTF_8))).hasStatus(400);
        assertThat(mvc.post().uri("/api/v1/admin/imports/contests").contentType("text/csv").content(csv).exchange())
                .as("토큰 없이는").hasStatus(401);
    }

    @Test
    void editingKeepsWhatTheFormDoesNotShow() {
        // 공공데이터에서 온 축제: 시군구 코드를 못 찾아 이름만 있는 경우
        Map<String, Object> f = festival("이름만 있는 축제");
        f.put("links", List.of(Map.of("url", "https://example.org/festival", "kind", "OFFICIAL", "primary", true)));
        long id = admin.body(send("POST", "/api/v1/admin/festivals", f)).get("id").asLong();
        jdbc.sql("UPDATE festival SET sigungu_name = '시험군' WHERE id = ?").param(id).update();
        jdbc.sql("UPDATE festival_link SET fail_count = 4, last_status = 404, last_checked_at = NOW(6), verified_on = '2026-12-01' "
                + "WHERE festival_id = ?").param(id).update();

        f.put("name", "이름을 고친 축제");
        f.put("place", "   ");
        assertThat(send("PUT", "/api/v1/admin/festivals/" + id, f)).hasStatus(204);

        Map<String, Object> row = jdbc.sql("SELECT sigungu_name, place FROM festival WHERE id = ?").param(id).query().singleRow();
        assertThat(row.get("sigungu_name")).as("화면에 없는 시군구 이름은 지우지 않는다").isEqualTo("시험군");
        assertThat(row.get("place")).as("빈칸만 있으면 모르는 값").isNull();
        Map<String, Object> link = jdbc.sql("SELECT fail_count, last_status, verified_on FROM festival_link WHERE festival_id = ?")
                .param(id).query().singleRow();
        assertThat(link.get("fail_count")).as("주소가 그대로면 점검 기록을 잇는다").isEqualTo(4);
        assertThat(link.get("last_status")).isEqualTo(404);
        assertThat(link.get("verified_on")).isNotNull();

        // 주소를 바꾸면 새 링크라서 기록이 없다
        f.put("links", List.of(Map.of("url", "https://example.org/new", "kind", "OFFICIAL", "primary", true)));
        assertThat(send("PUT", "/api/v1/admin/festivals/" + id, f)).hasStatus(204);
        assertThat(jdbc.sql("SELECT fail_count FROM festival_link WHERE festival_id = ?").param(id).query(Integer.class).single()).isZero();

        // 공모전도 같다
        long contestId = admin.body(send("POST", "/api/v1/admin/contests", contest("링크 기록이 있는 공모전"))).get("id").asLong();
        jdbc.sql("UPDATE contest_link SET fail_count = 2, last_status = 500 WHERE contest_id = ?").param(contestId).update();
        Map<String, Object> edited = contest("링크 기록이 있는 공모전");
        edited.put("organizerName", " ");
        assertThat(send("PUT", "/api/v1/admin/contests/" + contestId, edited)).hasStatus(204);
        assertThat(jdbc.sql("SELECT fail_count FROM contest_link WHERE contest_id = ?").param(contestId).query(Integer.class).single())
                .isEqualTo(2);
        assertThat(jdbc.sql("SELECT organizer_name FROM contest WHERE id = ?").param(contestId).query(String.class).optional())
                .as("빈칸만 있는 주관은 null").isEmpty();

        // 죽은 링크 수는 목록과 같은 기준: 숨기면 세지 않는다
        assertThat(admin.body(get("/api/v1/admin/stats")).get("deadLinks").asInt()).isEqualTo(1);
        assertThat(send("POST", "/api/v1/admin/contests/" + contestId + "/hide", null)).hasStatus(204);
        assertThat(admin.body(get("/api/v1/admin/stats")).get("deadLinks").asInt()).isZero();

        assertThat(get("/api/v1/admin/contests?page=99999999")).as("큰 쪽 번호도 오류 없이 빈 목록").hasStatusOk();
    }

    @Test
    void feedbackCanBeMovedThroughItsStates() {
        jdbc.sql("INSERT INTO feedback (message, choice_answer, created_at) VALUES ('<script>x</script> 필터가 불편해요', 'PARTLY', NOW(6))").update();
        JsonNode list = admin.body(get("/api/v1/admin/inbox/feedback?status=NEW"));
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("message").asString()).as("글자 그대로 돌려준다(화면이 이스케이프)").startsWith("<script>");
        long id = list.get(0).get("id").asLong();

        assertThat(send("PATCH", "/api/v1/admin/inbox/feedback/" + id, Map.of("status", "REJECTED", "rejectReason", "범위 밖"))).hasStatus(204);
        JsonNode rejected = admin.body(get("/api/v1/admin/inbox/feedback?status=REJECTED")).get(0);
        assertThat(rejected.get("rejectReason").asString()).isEqualTo("범위 밖");
        assertThat(rejected.get("resolvedAt").isNull()).isFalse();
        assertThat(admin.body(get("/api/v1/admin/inbox/feedback?status=NEW"))).isEmpty();
        assertThat(send("PATCH", "/api/v1/admin/inbox/feedback/999999", Map.of("status", "DONE"))).hasStatus(404);

        JsonNode stats = admin.body(get("/api/v1/admin/stats"));
        assertThat(stats.get("newFeedback").asLong()).isZero();
        assertThat(stats.get("members").asLong()).isZero();
    }

    @Test
    void statsCountVisitorsNotificationClicksAndHandledFeedback() {
        String a = "11111111-1111-4111-8111-111111111111";
        String b = "22222222-2222-4222-8222-222222222222";
        // 같은 사람이 두 번 와도 방문자는 한 명. 8일 전 기록은 7일 수치에 들지 않는다
        usage(a, "LANDING", "{\"source\":\"notify\",\"medium\":\"email\"}", 1);
        usage(a, "LIST_VIEW", null, 1);
        usage(b, "LANDING", "{\"source\":\"everytime\"}", 2);
        usage(b, "LANDING", "{\"source\":\"notify\",\"medium\":\"push\"}", 8);
        jdbc.sql("INSERT INTO feedback (message, status, created_at) VALUES ('가', 'DONE', NOW(6)), ('나', 'DONE', NOW(6)), "
                + "('다', 'REJECTED', NOW(6)), ('라', 'NEW', NOW(6))").update();

        JsonNode stats = admin.body(get("/api/v1/admin/stats"));

        assertThat(stats.get("visitors7d").asLong()).isEqualTo(2);
        assertThat(stats.get("visitorsTotal").asLong()).isEqualTo(2);
        assertThat(stats.get("notificationClicks7d").asLong()).isEqualTo(1);
        assertThat(stats.get("landingsBySource7d").get("notify").asLong()).isEqualTo(1);
        assertThat(stats.get("landingsBySource7d").get("everytime").asLong()).isEqualTo(1);
        assertThat(stats.get("feedbackByStatus").get("DONE").asLong()).isEqualTo(2);
        assertThat(stats.get("feedbackByStatus").get("REJECTED").asLong()).isEqualTo(1);
        assertThat(stats.get("feedbackByStatus").get("NEW").asLong()).isEqualTo(1);
    }

    void usage(String anonId, String type, String props, int daysAgo) {
        jdbc.sql("INSERT INTO usage_event (anon_id, type, props, at) VALUES (?, ?, ?, ?)")
                .params(anonId, type, props, java.time.LocalDateTime.now(clock).minusDays(daysAgo)).update();
    }

    MvcTestResult get(String uri) {
        return mvc.get().uri(uri).header("Authorization", bearer).exchange();
    }

    MvcTestResult send(String method, String uri, Object body) {
        var request = switch (method) {
            case "POST" -> mvc.post();
            case "PUT" -> mvc.put();
            case "PATCH" -> mvc.patch();
            default -> mvc.delete();
        };
        var spec = request.uri(uri).header("Authorization", bearer);
        return body == null ? spec.exchange()
                : spec.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).exchange();
    }

    MvcTestResult csv(String uri, byte[] body) {
        return mvc.post().uri(uri).header("Authorization", bearer).contentType("text/csv").content(body).exchange();
    }
}
