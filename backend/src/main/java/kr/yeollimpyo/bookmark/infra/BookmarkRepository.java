package kr.yeollimpyo.bookmark.infra;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 찜. 모든 조회·변경에 member_id 조건이 들어간다(남의 찜에 닿지 않게). */
@Repository
public class BookmarkRepository {

    public enum TargetType { CONTEST, FESTIVAL }

    /** 달력에 놓이는 한 줄. kind: APPLY_END(접수 마감), 일정 종류(BRIEFING 등), FESTIVAL */
    public record CalendarRow(TargetType type, long id, String title, String kind, String label,
                              LocalDate startDate, @Nullable LocalDate endDate, @Nullable LocalTime time) {}

    private final JdbcClient jdbc;

    public BookmarkRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 이미 있으면 아무 일도 하지 않는다(멱등). */
    public void add(long memberId, TargetType type, long targetId, LocalDateTime now) {
        jdbc.sql("INSERT IGNORE INTO bookmark (member_id, target_type, target_id, created_at) VALUES (?, ?, ?, ?)")
                .params(memberId, type.name(), targetId, now).update();
    }

    public void remove(long memberId, TargetType type, long targetId) {
        jdbc.sql("DELETE FROM bookmark WHERE member_id = ? AND target_type = ? AND target_id = ?")
                .params(memberId, type.name(), targetId).update();
    }

    public boolean exists(long memberId, TargetType type, long targetId) {
        return jdbc.sql("SELECT COUNT(*) FROM bookmark WHERE member_id = ? AND target_type = ? AND target_id = ?")
                .params(memberId, type.name(), targetId).query(Long.class).single() > 0;
    }

    public long count(long memberId) {
        return jdbc.sql("SELECT COUNT(*) FROM bookmark WHERE member_id = ?").param(memberId).query(Long.class).single();
    }

    /** 최근에 찜한 순. */
    public List<Long> targetIds(long memberId, TargetType type) {
        return jdbc.sql("SELECT target_id FROM bookmark WHERE member_id = ? AND target_type = ? ORDER BY id DESC")
                .params(memberId, type.name()).query(Long.class).list();
    }

    /** 찜한 공모전의 접수 마감일이 [from, to]에 드는 것. */
    public List<CalendarRow> contestDeadlines(long memberId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                SELECT c.id, c.title, c.apply_end_date, c.apply_end_time
                FROM bookmark b JOIN contest c ON c.id = b.target_id
                WHERE b.member_id = ? AND b.target_type = 'CONTEST' AND c.hidden_at IS NULL
                  AND c.apply_end_date BETWEEN ? AND ?""")
                .params(memberId, from, to)
                .query((rs, i) -> new CalendarRow(TargetType.CONTEST, rs.getLong("id"), rs.getString("title"),
                        "APPLY_END", "접수 마감", rs.getObject("apply_end_date", LocalDate.class), null,
                        rs.getObject("apply_end_time", LocalTime.class)))
                .list();
    }

    /** 찜한 공모전의 접수 외 일정(설명회, 예선, 본선, 발표 등) 중 기간이 [from, to]와 겹치는 것. 날짜 모름은 뺀다. */
    public List<CalendarRow> contestSchedules(long memberId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                SELECT c.id, c.title, s.kind, s.label, s.start_date, s.end_date, s.at_time
                FROM bookmark b
                JOIN contest c ON c.id = b.target_id
                JOIN contest_schedule s ON s.contest_id = c.id
                WHERE b.member_id = ? AND b.target_type = 'CONTEST' AND c.hidden_at IS NULL
                  AND s.kind <> 'APPLY' AND s.start_date IS NOT NULL
                  AND s.start_date <= ? AND COALESCE(s.end_date, s.start_date) >= ?""")
                .params(memberId, to, from)
                .query((rs, i) -> new CalendarRow(TargetType.CONTEST, rs.getLong("id"), rs.getString("title"),
                        rs.getString("kind"), rs.getString("label"), rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class), rs.getObject("at_time", LocalTime.class)))
                .list();
    }

    /** 찜한 축제 중 기간이 [from, to]와 겹치는 것. 종료일 모름은 시작일 하루로 본다. */
    public List<CalendarRow> festivals(long memberId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                SELECT f.id, f.name, f.start_date, f.end_date
                FROM bookmark b JOIN festival f ON f.id = b.target_id
                WHERE b.member_id = ? AND b.target_type = 'FESTIVAL' AND f.hidden_at IS NULL
                  AND f.start_date <= ? AND COALESCE(f.end_date, f.start_date) >= ?""")
                .params(memberId, to, from)
                .query((rs, i) -> new CalendarRow(TargetType.FESTIVAL, rs.getLong("id"), rs.getString("name"),
                        "FESTIVAL", "축제", rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class), null))
                .list();
    }
}
