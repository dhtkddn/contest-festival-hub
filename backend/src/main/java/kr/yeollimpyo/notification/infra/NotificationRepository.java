package kr.yeollimpyo.notification.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import kr.yeollimpyo.notification.domain.NotificationSettings;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 알림 설정, 기기 토큰, 발송 대상 조회, 발송 기록. */
@Repository
public class NotificationRepository {

    public enum Channel { EMAIL, PUSH }

    /** 알림 후보 한 줄: 누구에게, 무엇을, 기준일(마감일 또는 시작일)은 언제인지. */
    public record Candidate(long memberId, String email, NotificationSettings settings, String targetType,
                            long targetId, String title, LocalDate baseDate, @Nullable LocalTime endTime) {}

    private static final String SETTING_COLUMNS = """
            s.member_id AS has_setting, s.push_enabled, s.email_enabled, s.d7, s.d3, s.d1, s.d0, s.festival_eve""";

    private final JdbcClient jdbc;

    public NotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---- 설정

    public Optional<NotificationSettings> findSettings(long memberId) {
        return jdbc.sql("SELECT " + SETTING_COLUMNS + " FROM notification_setting s WHERE s.member_id = ?")
                .param(memberId).query((rs, i) -> settings(rs)).optional();
    }

    public void saveSettings(long memberId, NotificationSettings s, LocalDateTime now) {
        jdbc.sql("""
                INSERT INTO notification_setting
                    (member_id, push_enabled, email_enabled, d7, d3, d1, d0, festival_eve, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE push_enabled = VALUES(push_enabled), email_enabled = VALUES(email_enabled),
                    d7 = VALUES(d7), d3 = VALUES(d3), d1 = VALUES(d1), d0 = VALUES(d0),
                    festival_eve = VALUES(festival_eve), updated_at = VALUES(updated_at)""")
                .params(memberId, s.pushEnabled(), s.emailEnabled(), s.d7(), s.d3(), s.d1(), s.d0(), s.festivalEve(), now)
                .update();
    }

    private static NotificationSettings settings(ResultSet rs) throws SQLException {
        if (rs.getObject("has_setting") == null) return NotificationSettings.DEFAULT;
        return new NotificationSettings(rs.getBoolean("push_enabled"), rs.getBoolean("email_enabled"),
                rs.getBoolean("d7"), rs.getBoolean("d3"), rs.getBoolean("d1"), rs.getBoolean("d0"),
                rs.getBoolean("festival_eve"));
    }

    // ---- 기기 토큰

    public long countDeviceTokens(long memberId) {
        return jdbc.sql("SELECT COUNT(*) FROM device_token WHERE member_id = ?").param(memberId)
                .query(Long.class).single();
    }

    /** 같은 기기에서 다른 계정으로 로그인하면 토큰의 주인을 바꾼다(앞 계정의 알림이 이 기기로 가지 않게). */
    public void upsertDeviceToken(long memberId, String token, String platform, LocalDateTime now) {
        jdbc.sql("""
                INSERT INTO device_token (member_id, token, platform, last_seen_at) VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE member_id = VALUES(member_id), platform = VALUES(platform),
                    last_seen_at = VALUES(last_seen_at)""")
                .params(memberId, token, platform, now).update();
    }

    public boolean hasDeviceToken(long memberId, String token) {
        return jdbc.sql("SELECT COUNT(*) FROM device_token WHERE member_id = ? AND token = ?")
                .params(memberId, token).query(Long.class).single() > 0;
    }

    /** 내 토큰만 지운다. */
    public void deleteDeviceToken(long memberId, String token) {
        jdbc.sql("DELETE FROM device_token WHERE member_id = ? AND token = ?").params(memberId, token).update();
    }

    public List<String> deviceTokens(long memberId) {
        return jdbc.sql("SELECT token FROM device_token WHERE member_id = ? ORDER BY id").param(memberId)
                .query(String.class).list();
    }

    public void deleteDeviceTokens(Collection<String> tokens) {
        if (tokens.isEmpty()) return;
        jdbc.sql("DELETE FROM device_token WHERE token IN (:tokens)").param("tokens", tokens).update();
    }

    // ---- 발송 대상

    /** 인증을 마친 회원이 찜한, 숨기지 않은 공모전 중 접수 마감일이 주어진 날짜들에 드는 것. */
    public List<Candidate> contestCandidates(Collection<LocalDate> endDates) {
        return jdbc.sql("SELECT b.member_id, m.email, c.id, c.title, c.apply_end_date AS base_date, "
                        + "c.apply_end_time AS end_time, " + SETTING_COLUMNS + """
                         FROM bookmark b
                        JOIN member m ON m.id = b.member_id
                        JOIN contest c ON c.id = b.target_id
                        LEFT JOIN notification_setting s ON s.member_id = b.member_id
                        WHERE b.target_type = 'CONTEST' AND m.email_verified_at IS NOT NULL
                          AND c.hidden_at IS NULL AND c.apply_end_date IN (:dates)
                        ORDER BY b.member_id, c.apply_end_date, c.id""")
                .param("dates", endDates)
                .query((rs, i) -> candidate(rs, "CONTEST")).list();
    }

    /** 인증을 마친 회원이 찜한, 숨기지 않은 축제 중 주어진 날에 시작하는 것. */
    public List<Candidate> festivalCandidates(LocalDate startDate) {
        return jdbc.sql("SELECT b.member_id, m.email, f.id, f.name AS title, f.start_date AS base_date, "
                        + "NULL AS end_time, " + SETTING_COLUMNS + """
                         FROM bookmark b
                        JOIN member m ON m.id = b.member_id
                        JOIN festival f ON f.id = b.target_id
                        LEFT JOIN notification_setting s ON s.member_id = b.member_id
                        WHERE b.target_type = 'FESTIVAL' AND m.email_verified_at IS NOT NULL
                          AND f.hidden_at IS NULL AND f.start_date = :date
                        ORDER BY b.member_id, f.id""")
                .param("date", startDate)
                .query((rs, i) -> candidate(rs, "FESTIVAL")).list();
    }

    private static Candidate candidate(ResultSet rs, String targetType) throws SQLException {
        return new Candidate(rs.getLong("member_id"), rs.getString("email"), settings(rs), targetType,
                rs.getLong("id"), rs.getString("title"), rs.getObject("base_date", LocalDate.class),
                rs.getObject("end_time", LocalTime.class));
    }

    // ---- 발송 기록

    /**
     * 이 알림을 보낼 권리를 잡는다. 유니크 키 덕분에 같은 알림은 한 번만 잡힌다.
     * 전에 실패한 건은 다시 잡을 수 있다.
     *
     * @return 잡았으면 true(보내도 된다)
     */
    public boolean claim(String dedupKey, long memberId, LocalDate sendDate, Channel channel, String targetType,
                         long targetId, String trigger, LocalDateTime now) {
        int inserted = jdbc.sql("""
                INSERT IGNORE INTO notification_log
                    (member_id, send_date, channel, target_type, target_id, trigger_kind, status, dedup_key, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)""")
                .params(memberId, sendDate, channel.name(), targetType, targetId, trigger, dedupKey, now).update();
        if (inserted == 1) return true;
        return jdbc.sql("""
                UPDATE notification_log SET status = 'PENDING', send_date = ?
                WHERE dedup_key = ? AND status = 'FAILED'""")
                .params(sendDate, dedupKey).update() == 1;
    }

    public void mark(Collection<String> dedupKeys, boolean sent) {
        if (dedupKeys.isEmpty()) return;
        jdbc.sql("UPDATE notification_log SET status = :status WHERE dedup_key IN (:keys)")
                .param("status", sent ? "SENT" : "FAILED").param("keys", dedupKeys).update();
    }
}
