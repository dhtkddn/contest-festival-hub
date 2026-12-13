package kr.yeollimpyo.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.common.push.PushPort;
import kr.yeollimpyo.notification.application.DailyNotificationService;
import kr.yeollimpyo.notification.application.DailyNotificationService.Result;
import kr.yeollimpyo.support.CapturedMails;
import kr.yeollimpyo.support.CapturedMails.Mail;
import kr.yeollimpyo.support.CapturedMails.Mailbox;
import kr.yeollimpyo.support.IntegrationTestContainers;
import kr.yeollimpyo.support.MemberFixture;
import kr.yeollimpyo.support.MemberFixture.Login;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 찜 알림. 6단계 완료 조건: 중복 발송과 야간 발송이 없음.
 * 기준일은 2026-12-13(일). 3일 뒤 = 12-16, 내일 = 12-14, 7일 뒤 = 12-20.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00"
})
@AutoConfigureMockMvc
@Import({IntegrationTestContainers.class, CapturedMails.class, NotificationIT.RecordingPush.Config.class})
class NotificationIT {

    static final String EMAIL = "student@example.org";
    static final LocalDateTime NINE = LocalDateTime.parse("2026-12-13T09:00:00");

    /** 푸시 서비스 자리에 끼우는 기록기. */
    static class RecordingPush implements PushPort {
        volatile boolean configured;
        final List<String> bodies = new ArrayList<>();
        final List<List<String>> tokenLists = new ArrayList<>();
        List<String> dead = List.of();

        @Override
        public boolean configured() {
            return configured;
        }

        @Override
        public List<String> send(List<String> tokens, String title, String body, String link) {
            tokenLists.add(tokens);
            bodies.add(body);
            return dead;
        }

        @TestConfiguration(proxyBeanMethods = false)
        static class Config {
            @Bean
            @Primary
            RecordingPush recordingPush() {
                return new RecordingPush();
            }
        }
    }

    @Autowired JdbcClient jdbc;
    @Autowired MockMvcTester mvc;
    @Autowired ObjectMapper json;
    @Autowired Mailbox mailbox;
    @Autowired StringRedisTemplate redis;
    @Autowired DailyNotificationService service;
    @Autowired RecordingPush push;
    MemberFixture members;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM member").update();
        jdbc.sql("DELETE FROM contest WHERE import_key LIKE 'notify:%'").update();
        jdbc.sql("DELETE FROM festival WHERE source_key LIKE 'notify:%'").update();
        redis.execute((RedisCallback<Object>) c -> {
            c.serverCommands().flushAll();
            return null;
        });
        mailbox.clear();
        push.configured = false;
        push.bodies.clear();
        push.tokenLists.clear();
        push.dead = List.of();
        members = new MemberFixture(mvc, json, mailbox);
    }

    // ---- 완료 조건

    @Test
    void severalItemsGoOutAsOneMailAndASecondRunSendsNothing() {
        long me = verified(EMAIL);
        bookmarkContest(me, contest("삼일뒤 공모전", "2026-12-16", null));
        bookmarkContest(me, contest("내일 공모전", "2026-12-14", null));
        bookmarkContest(me, contest("칠일뒤 공모전", "2026-12-20", null)); // 기본 설정은 7일 전이 꺼져 있다
        bookmarkContest(me, contest("이미 끝난 공모전", "2026-12-12", null));
        long hidden = contest("숨긴 공모전", "2026-12-16", null);
        jdbc.sql("UPDATE contest SET hidden_at = NOW(6) WHERE id = ?").param(hidden).update();
        bookmarkContest(me, hidden);
        bookmarkFestival(me, festival("내일 축제", "2026-12-14"));
        bookmarkFestival(me, festival("모레 축제", "2026-12-15"));
        mailbox.clear();

        Result first = service.run(NINE);

        assertThat(first).isEqualTo(new Result(false, 1, 0, 3));
        List<Mail> mails = notificationMails();
        assertThat(mails).hasSize(1);
        assertThat(mails.getFirst().subject()).isEqualTo("[열림표] 찜한 일정 알림 3건");
        assertThat(mails.getFirst().text())
                .contains("3일 뒤 마감 12.16(수): 삼일뒤 공모전", "내일 마감 12.14(월): 내일 공모전", "내일 시작 12.14(월): 내일 축제")
                .contains("/unsubscribe?token=")
                .doesNotContain("칠일뒤", "이미 끝난", "숨긴", "모레");

        Result second = service.run(NINE.plusMinutes(5));
        Result third = service.run(NINE.plusHours(3));

        assertThat(second).isEqualTo(new Result(false, 0, 0, 0));
        assertThat(third).isEqualTo(new Result(false, 0, 0, 0));
        assertThat(notificationMails()).hasSize(1);
        assertThat(logCount("SENT")).isEqualTo(3);
    }

    @Test
    void nothingIsSentBetweenNineAtNightAndEightInTheMorning() {
        long me = verified(EMAIL);
        bookmarkContest(me, contest("내일 공모전", "2026-12-14", null));
        mailbox.clear();

        for (String night : List.of("2026-12-13T21:00:00", "2026-12-13T23:59:59", "2026-12-13T00:00:00",
                "2026-12-13T03:30:00", "2026-12-13T07:59:59")) {
            assertThat(service.run(LocalDateTime.parse(night))).as(night).isEqualTo(new Result(true, 0, 0, 0));
        }
        assertThat(notificationMails()).isEmpty();
        assertThat(logCount(null)).as("밤에는 발송 기록도 잡지 않는다(아침 발송을 막지 않게)").isZero();

        assertThat(service.run(LocalDateTime.parse("2026-12-13T20:59:59")).mails()).isEqualTo(1);
    }

    @Test
    void aChangedDeadlineIsNotifiedAgainForTheNewDate() {
        long me = verified(EMAIL);
        long contest = contest("일정이 밀린 공모전", "2026-12-16", null);
        bookmarkContest(me, contest);
        mailbox.clear();
        assertThat(service.run(NINE).mails()).isEqualTo(1);

        jdbc.sql("UPDATE contest SET apply_end_date = '2026-12-23' WHERE id = ?").param(contest).update();

        assertThat(service.run(NINE.plusDays(3)).mails()).as("옛 마감일(12-16)에는 알리지 않는다").isZero();
        assertThat(service.run(NINE.plusDays(7)).mails()).as("새 마감 3일 전(12-20)에 다시 알린다").isEqualTo(1);
        assertThat(notificationMails().getLast().text()).contains("3일 뒤 마감 12.23(수)");
    }

    @Test
    void aFailedSendIsRetriedOnceAndNotDuplicated() {
        long me = verified(EMAIL);
        bookmarkContest(me, contest("내일 공모전", "2026-12-14", null));
        mailbox.clear();

        mailbox.failing = true;
        assertThat(service.run(NINE)).isEqualTo(new Result(false, 0, 0, 0));
        assertThat(logCount("FAILED")).isEqualTo(1);

        mailbox.failing = false;
        assertThat(service.run(NINE.plusMinutes(10)).mails()).isEqualTo(1);
        assertThat(service.run(NINE.plusMinutes(20)).mails()).isZero();
        assertThat(notificationMails()).hasSize(1);
        assertThat(logCount("SENT")).isEqualTo(1);
    }

    @Test
    void todaysDeadlineIsSkippedOnceTheClosingTimeHasPassed() {
        Login login = members.verifiedMember(EMAIL);
        long me = memberId(EMAIL);
        put(login, settings(true, true, false, false, false, true, false));
        bookmarkContest(me, contest("아침에 끝난 공모전", "2026-12-13", "08:00:00"));
        bookmarkContest(me, contest("저녁에 끝나는 공모전", "2026-12-13", "18:00:00"));
        mailbox.clear();

        assertThat(service.run(NINE).items()).isEqualTo(1);
        assertThat(notificationMails().getFirst().text())
                .contains("오늘 마감(18:00까지) 12.13(일): 저녁에 끝나는 공모전").doesNotContain("아침에 끝난");
    }

    // ---- 설정과 권한

    @Test
    void settingsStartWithDefaultsAndBelongToTheTokenOwner() {
        assertThat(mvc.get().uri("/api/v1/me/notification-settings").exchange()).hasStatus(401);
        assertThat(mvc.post().uri("/api/v1/me/device-tokens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"abc\",\"platform\":\"ANDROID\"}").exchange()).hasStatus(401);

        Login a = members.verifiedMember(EMAIL);
        Login b = members.verifiedMember("other@example.org");

        JsonNode defaults = members.body(get(a));
        assertThat(defaults.get("emailEnabled").asBoolean()).isTrue();
        assertThat(defaults.get("d3").asBoolean()).isTrue();
        assertThat(defaults.get("d7").asBoolean()).isFalse();

        assertThat(put(a, settings(false, true, true, false, false, false, false))).hasStatusOk();

        assertThat(members.body(get(a)).get("d7").asBoolean()).isTrue();
        assertThat(members.body(get(a)).get("pushEnabled").asBoolean()).isFalse();
        assertThat(members.body(get(b)).get("d7").asBoolean()).as("남의 설정은 그대로").isFalse();

        Map<String, Object> missing = new java.util.HashMap<>(settings(true, true, true, true, true, true, true));
        missing.remove("d0");
        assertThat(put(a, missing)).hasStatus(400);
    }

    @Test
    void turnedOffTimingsAndTurnedOffEmailSendNothing() {
        Login login = members.verifiedMember(EMAIL);
        long me = memberId(EMAIL);
        bookmarkContest(me, contest("내일 공모전", "2026-12-14", null));
        bookmarkFestival(me, festival("내일 축제", "2026-12-14"));
        mailbox.clear();

        put(login, settings(true, true, true, true, false, true, false)); // 전날 알림과 축제 알림만 끔
        assertThat(service.run(NINE).mails()).isZero();

        put(login, settings(true, false, true, true, true, true, true)); // 이메일 끔
        assertThat(service.run(NINE.plusMinutes(1)).mails()).isZero();
        assertThat(notificationMails()).isEmpty();
    }

    @Test
    void membersWhoHaveNotVerifiedTheirEmailGetNothing() {
        assertThat(members.signup(EMAIL)).hasStatus(202);
        members.lastMailTo(EMAIL, 1);
        bookmarkContest(memberId(EMAIL), contest("내일 공모전", "2026-12-14", null));
        mailbox.clear();

        assertThat(service.run(NINE).mails()).isZero();
    }

    @Test
    void theLinkInTheMailTurnsEmailOffAndAForgedOneDoesNot() {
        Login a = members.verifiedMember(EMAIL);
        Login b = members.verifiedMember("other@example.org");
        long me = memberId(EMAIL);
        bookmarkContest(me, contest("내일 공모전", "2026-12-14", null));
        mailbox.clear();
        service.run(NINE);
        var m = java.util.regex.Pattern.compile("token=(\\S+)").matcher(notificationMails().getFirst().text());
        assertThat(m.find()).isTrue();
        String token = m.group(1);

        // 번호만 남의 것으로 바꾼 값은 서명이 맞지 않는다
        String forged = memberId("other@example.org") + token.substring(token.indexOf('.'));
        assertThat(members.post("/api/v1/notifications/unsubscribe", Map.of("token", forged))).hasStatus(400);
        assertThat(members.post("/api/v1/notifications/unsubscribe", Map.of("token", "1.x"))).hasStatus(400);
        assertThat(members.body(get(b)).get("emailEnabled").asBoolean()).isTrue();

        assertThat(members.post("/api/v1/notifications/unsubscribe", Map.of("token", token))).hasStatus(204);

        assertThat(members.body(get(a)).get("emailEnabled").asBoolean()).isFalse();
        assertThat(members.body(get(a)).get("d3").asBoolean()).as("다른 설정은 그대로").isTrue();
        bookmarkContest(me, contest("또 내일 공모전", "2026-12-14", null));
        assertThat(service.run(NINE.plusMinutes(1)).mails()).isZero();

        // 탈퇴한 뒤의 링크도 같은 응답
        jdbc.sql("DELETE FROM member WHERE id = ?").param(me).update();
        assertThat(members.post("/api/v1/notifications/unsubscribe", Map.of("token", token))).hasStatus(204);
    }

    // ---- 기기 토큰과 푸시

    @Test
    void deviceTokensCanOnlyBeRemovedByTheirOwnerAndFollowTheLatestLogin() {
        Login a = members.verifiedMember(EMAIL);
        Login b = members.verifiedMember("other@example.org");

        assertThat(device(a, "POST", "device-token-1")).hasStatus(204);
        assertThat(device(a, "POST", "device-token-1")).as("다시 보내도 한 줄").hasStatus(204);
        assertThat(tokensOf(EMAIL)).containsExactly("device-token-1");

        assertThat(device(b, "DELETE", "device-token-1")).hasStatus(204);
        assertThat(tokensOf(EMAIL)).as("남이 지울 수 없다").containsExactly("device-token-1");

        assertThat(device(b, "POST", "device-token-1")).as("같은 기기에서 다른 계정으로 로그인").hasStatus(204);
        assertThat(tokensOf(EMAIL)).isEmpty();
        assertThat(tokensOf("other@example.org")).containsExactly("device-token-1");

        assertThat(device(a, "POST", "has space")).hasStatus(400);
    }

    @Test
    void pushIsBundledNotRepeatedAndDeadTokensAreRemoved() {
        Login login = members.verifiedMember(EMAIL);
        long me = memberId(EMAIL);
        bookmarkContest(me, contest("내일 공모전", "2026-12-14", null));
        bookmarkFestival(me, festival("내일 축제", "2026-12-14"));
        device(login, "POST", "alive");
        device(login, "POST", "dead");
        mailbox.clear();

        assertThat(service.run(NINE).pushes()).as("푸시 서비스 설정이 없으면 건너뛴다").isZero();
        assertThat(logCount("SENT")).as("메일 기록만").isEqualTo(2);

        push.configured = true;
        push.dead = List.of("dead");
        assertThat(service.run(NINE.plusMinutes(1))).isEqualTo(new Result(false, 0, 1, 0));
        assertThat(push.bodies).containsExactly("내일 마감 12.14(월): 내일 공모전 외 1건");
        assertThat(push.tokenLists.getFirst()).containsExactly("alive", "dead");
        assertThat(tokensOf(EMAIL)).containsExactly("alive");

        assertThat(service.run(NINE.plusMinutes(2)).pushes()).isZero();
        assertThat(push.bodies).hasSize(1);
    }

    @Test
    void withdrawalRemovesSettingsTokensAndSendHistory() {
        Login login = members.verifiedMember(EMAIL);
        long me = memberId(EMAIL);
        put(login, settings(true, true, true, true, true, true, true));
        device(login, "POST", "device-token-1");
        bookmarkContest(me, contest("내일 공모전", "2026-12-14", null));
        service.run(NINE);
        assertThat(logCount(null)).isEqualTo(1);

        assertThat(mvc.delete().uri("/api/v1/me").header("Authorization", login.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("password", MemberFixture.PASSWORD))).exchange()).hasStatus(204);

        for (String table : List.of("notification_setting", "device_token", "notification_log", "bookmark")) {
            assertThat(jdbc.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single()).as(table).isZero();
        }
    }

    // ---- 도우미

    long verified(String email) {
        members.verifiedMember(email);
        return memberId(email);
    }

    long memberId(String email) {
        return jdbc.sql("SELECT id FROM member WHERE email = ?").param(email).query(Long.class).single();
    }

    long contest(String title, String endDate, String endTime) {
        String key = "notify:" + title.hashCode();
        jdbc.sql("INSERT INTO contest (import_key, title, host_name, apply_end_date, apply_end_time) VALUES (?, ?, '주최', ?, ?)")
                .params(key, title, endDate, endTime).update();
        return jdbc.sql("SELECT id FROM contest WHERE import_key = ?").param(key).query(Long.class).single();
    }

    long festival(String name, String startDate) {
        String key = "notify:" + name.hashCode();
        jdbc.sql("""
                INSERT INTO festival (name, sido_code, start_date, source, source_key)
                VALUES (?, (SELECT code FROM region WHERE parent_code IS NULL ORDER BY code LIMIT 1), ?, 'ADMIN', ?)""")
                .params(name, startDate, key).update();
        return jdbc.sql("SELECT id FROM festival WHERE source_key = ?").param(key).query(Long.class).single();
    }

    void bookmarkContest(long memberId, long id) {
        jdbc.sql("INSERT INTO bookmark (member_id, target_type, target_id, created_at) VALUES (?, 'CONTEST', ?, NOW(6))")
                .params(memberId, id).update();
    }

    void bookmarkFestival(long memberId, long id) {
        jdbc.sql("INSERT INTO bookmark (member_id, target_type, target_id, created_at) VALUES (?, 'FESTIVAL', ?, NOW(6))")
                .params(memberId, id).update();
    }

    List<Mail> notificationMails() {
        return mailbox.all().stream().filter(m -> m.subject().contains("찜한 일정 알림")).toList();
    }

    long logCount(String status) {
        return status == null
                ? jdbc.sql("SELECT COUNT(*) FROM notification_log").query(Long.class).single()
                : jdbc.sql("SELECT COUNT(*) FROM notification_log WHERE status = ?").param(status).query(Long.class).single();
    }

    List<String> tokensOf(String email) {
        return jdbc.sql("SELECT token FROM device_token WHERE member_id = ? ORDER BY id").param(memberId(email))
                .query(String.class).list();
    }

    static Map<String, Object> settings(boolean push, boolean email, boolean d7, boolean d3, boolean d1, boolean d0,
                                        boolean eve) {
        return Map.of("pushEnabled", push, "emailEnabled", email, "d7", d7, "d3", d3, "d1", d1, "d0", d0,
                "festivalEve", eve);
    }

    MvcTestResult get(Login login) {
        return mvc.get().uri("/api/v1/me/notification-settings").header("Authorization", login.bearer()).exchange();
    }

    MvcTestResult put(Login login, Map<String, Object> body) {
        return mvc.put().uri("/api/v1/me/notification-settings").header("Authorization", login.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).exchange();
    }

    MvcTestResult device(Login login, String method, String token) {
        var request = method.equals("POST") ? mvc.post() : mvc.delete();
        Map<String, Object> body = method.equals("POST") ? Map.of("token", token, "platform", "ANDROID") : Map.of("token", token);
        return request.uri("/api/v1/me/device-tokens").header("Authorization", login.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).exchange();
    }
}
