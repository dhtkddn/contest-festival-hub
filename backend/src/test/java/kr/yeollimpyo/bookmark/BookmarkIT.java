package kr.yeollimpyo.bookmark;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import kr.yeollimpyo.support.CapturedMails;
import kr.yeollimpyo.support.CapturedMails.Mailbox;
import kr.yeollimpyo.support.IntegrationTestContainers;
import kr.yeollimpyo.support.MemberFixture;
import kr.yeollimpyo.support.MemberFixture.Login;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 찜과 내 달력. 기준일은 2026-12-13(KST).
 * 검토 초점: 남의 찜이 보이거나 지워지지 않음, 멱등, 숨긴 대상, 달력의 달 경계와 날짜 모름.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00"
})
@AutoConfigureMockMvc
@Import({IntegrationTestContainers.class, CapturedMails.class})
class BookmarkIT {

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired Mailbox mailbox;
    @Autowired StringRedisTemplate redis;
    MemberFixture members;
    Login me;
    Login other;

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM member").update();
        jdbc.sql("DELETE FROM contest").update();
        jdbc.sql("DELETE FROM festival").update();
        redis.execute((RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
        mailbox.clear();
        members = new MemberFixture(mvc, json, mailbox);
        me = members.verifiedMember("me@example.org");
        other = members.verifiedMember("other@example.org");
    }

    @Test
    void bookmarkingIsIdempotentAndListsNewestFirstIncludingClosedOnes() {
        long open = contest("열린 공모전", "2026-12-31", false);
        long closed = contest("마감된 공모전", "2026-12-01", false);

        assertThat(put(me, "contests", open)).hasStatus(204);
        assertThat(put(me, "contests", open)).hasStatus(204);
        assertThat(put(me, "contests", closed)).hasStatus(204);

        assertThat(jdbc.sql("SELECT COUNT(*) FROM bookmark").query(Long.class).single()).isEqualTo(2);
        JsonNode items = get(me, "/api/v1/me/bookmarks/contests").get("items");
        assertThat(ids(items)).containsExactly(closed, open);
        assertThat(items.get(0).get("status").asString()).isEqualTo("CLOSED");
        assertThat(ids(get(me, "/api/v1/me/bookmarks/ids").get("contestIds"))).containsExactly(closed, open);
    }

    @Test
    void membersOnlySeeAndRemoveTheirOwnBookmarks() {
        long contest = contest("공모전", "2026-12-31", false);
        long festival = festival("축제", "2026-12-20", "2026-12-25", false);
        put(me, "contests", contest);
        put(me, "festivals", festival);

        assertThat(get(other, "/api/v1/me/bookmarks/ids").get("contestIds").isEmpty()).isTrue();
        assertThat(get(other, "/api/v1/me/bookmarks/festivals").get("items").isEmpty()).isTrue();
        assertThat(get(other, "/api/v1/me/calendar?month=2026-12").get("items").isEmpty()).isTrue();

        // 남이 같은 대상에 대해 해제를 불러도 내 찜은 그대로다
        assertThat(delete(other, "contests", contest)).hasStatus(204);
        assertThat(ids(get(me, "/api/v1/me/bookmarks/ids").get("contestIds"))).containsExactly(contest);
        assertThat(ids(get(me, "/api/v1/me/bookmarks/festivals").get("items"))).containsExactly(festival);
    }

    @Test
    void removingIsIdempotentAndContestAndFestivalWithTheSameNumberAreSeparate() {
        long contest = contest("공모전", "2026-12-31", false);
        jdbc.sql("INSERT INTO festival (id, name, sido_code, start_date, source) VALUES (?, '같은 번호 축제', '11', '2026-12-20', 'ADMIN')")
                .param(contest).update();
        put(me, "contests", contest);
        put(me, "festivals", contest);

        assertThat(delete(me, "contests", contest)).hasStatus(204);
        assertThat(delete(me, "contests", contest)).hasStatus(204);

        JsonNode ids = get(me, "/api/v1/me/bookmarks/ids");
        assertThat(ids.get("contestIds").isEmpty()).isTrue();
        assertThat(ids(ids.get("festivalIds"))).containsExactly(contest);
    }

    @Test
    void unknownOrHiddenTargetsCannotBeBookmarkedAndHiddenOnesDropOutOfLists() {
        long hidden = contest("숨긴 공모전", "2026-12-31", true);
        long visible = contest("보이는 공모전", "2026-12-31", false);

        assertThat(put(me, "contests", hidden)).hasStatus(404);
        assertThat(put(me, "contests", 999_999)).hasStatus(404);
        assertThat(put(me, "festivals", 999_999)).hasStatus(404);
        assertThat(put(me, "posters", visible)).hasStatus(400);

        put(me, "contests", visible);
        jdbc.sql("UPDATE contest SET hidden_at = '2026-12-13 00:00:00' WHERE id = ?").param(visible).update(); // 찜한 뒤 숨김
        assertThat(get(me, "/api/v1/me/bookmarks/contests").get("items").isEmpty()).isTrue();
        assertThat(get(me, "/api/v1/me/calendar?month=2026-12").get("items").isEmpty()).isTrue();
        assertThat(delete(me, "contests", visible)).hasStatus(204); // 숨겨져도 해제는 된다
    }

    @Test
    void calendarShowsDeadlinesSchedulesAndFestivalsThatTouchTheMonth() {
        long contest = contest("과학 탐구 대회", "2026-12-31", false);
        jdbc.sql("""
                INSERT INTO contest_schedule (contest_id, kind, label, start_date, end_date, at_time, sort_order)
                VALUES (?, 'APPLY', '접수', '2026-12-01', '2026-12-31', NULL, 1),
                       (?, 'PRELIM', '예선', '2026-12-28', '2027-01-03', NULL, 2),
                       (?, 'FINAL', '본선', '2027-01-10', NULL, '14:00:00', 3),
                       (?, 'ANNOUNCE', '발표', NULL, NULL, NULL, 4)""")
                .params(contest, contest, contest, contest).update();
        long crossing = festival("해넘이 축제", "2026-12-30", "2027-01-02", false);
        long oneDay = festival("하루 축제", "2027-01-15", null, false);
        long notMine = festival("찜하지 않은 축제", "2026-12-20", "2026-12-21", false);
        put(me, "contests", contest);
        put(me, "festivals", crossing);
        put(me, "festivals", oneDay);
        put(other, "festivals", notMine);

        JsonNode december = get(me, "/api/v1/me/calendar?month=2026-12");
        assertThat(december.get("month").asString()).isEqualTo("2026-12");
        assertThat(labels(december)).containsExactly("예선", "해넘이 축제:축제", "접수 마감"); // 12/28, 12/30, 12/31
        JsonNode deadline = december.get("items").get(2);
        assertThat(deadline.get("kind").asString()).isEqualTo("APPLY_END");
        assertThat(deadline.get("startDate").asString()).isEqualTo("2026-12-31");
        assertThat(deadline.get("title").asString()).isEqualTo("과학 탐구 대회");

        JsonNode january = get(me, "/api/v1/me/calendar?month=2027-01");
        // 달을 넘어온 것도 나오고, 날짜를 모르는 "발표"는 지어내지 않고 뺀다
        assertThat(labels(january)).containsExactly("예선", "해넘이 축제:축제", "본선", "하루 축제:축제");
        assertThat(january.get("items").get(2).get("time").asString()).isEqualTo("14:00:00");
        assertThat(january.get("items").get(3).get("endDate").isNull()).isTrue();

        assertThat(get(me, "/api/v1/me/calendar?month=2027-02").get("items").isEmpty()).isTrue();
        assertThat(mvc.get().uri("/api/v1/me/calendar?month=2027-13").header("Authorization", me.bearer()).exchange())
                .hasStatus(400);
    }

    // ---- 도우미 ----

    private MvcTestResult put(Login login, String type, long id) {
        return mvc.put().uri("/api/v1/me/bookmarks/" + type + "/" + id).header("Authorization", login.bearer()).exchange();
    }

    private MvcTestResult delete(Login login, String type, long id) {
        return mvc.delete().uri("/api/v1/me/bookmarks/" + type + "/" + id).header("Authorization", login.bearer()).exchange();
    }

    private JsonNode get(Login login, String uri) {
        MvcTestResult result = mvc.get().uri(uri).header("Authorization", login.bearer()).exchange();
        assertThat(result).as(uri).hasStatusOk();
        return members.body(result);
    }

    private static List<Long> ids(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        array.forEach(n -> ids.add(n.isNumber() ? n.asLong() : n.get("id").asLong()));
        return ids;
    }

    /** 공모전 일정은 라벨만, 축제는 "이름:축제". */
    private static List<String> labels(JsonNode calendar) {
        List<String> labels = new ArrayList<>();
        calendar.get("items").forEach(n -> labels.add(n.get("type").asString().equals("FESTIVAL")
                ? n.get("title").asString() + ":" + n.get("label").asString() : n.get("label").asString()));
        return labels;
    }

    private long contest(String title, String end, boolean hidden) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO contest (title, host_name, apply_end_date, hidden_at) VALUES (?, '테스트 주최', ?, ?)")
                .params(title, end, hidden ? "2026-12-01 00:00:00" : null).update(keys);
        return keys.getKey().longValue();
    }

    private long festival(String name, String start, String end, boolean hidden) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO festival (name, sido_code, start_date, end_date, source, hidden_at) VALUES (?, '11', ?, ?, 'ADMIN', ?)")
                .params(name, start, end, hidden ? "2026-12-01 00:00:00" : null).update(keys);
        return keys.getKey().longValue();
    }
}
