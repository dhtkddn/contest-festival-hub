package kr.yeollimpyo.linkcheck;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class LinkCheckRepository {

    public enum TargetType { CONTEST, FESTIVAL }

    public record Target(TargetType type, long linkId, String url) {}

    public record DeadLink(TargetType targetType, long targetId, String title, String url, String kind,
                           Integer lastStatus, int failCount, LocalDateTime lastCheckedAt) {}

    private final JdbcClient jdbc;

    public LinkCheckRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 보이는 것 중 아직 끝나지 않은 공모전·축제의 링크. 끝난 것은 점검해도 고칠 일이 없어서 뺀다. */
    public List<Target> targets(LocalDate today) {
        return jdbc.sql("""
                SELECT 'CONTEST' AS type, l.id AS link_id, l.url
                  FROM contest_link l JOIN contest c ON c.id = l.contest_id
                 WHERE c.hidden_at IS NULL AND c.apply_end_date >= :today
                UNION ALL
                SELECT 'FESTIVAL', l.id, l.url
                  FROM festival_link l JOIN festival f ON f.id = l.festival_id
                 WHERE f.hidden_at IS NULL AND COALESCE(f.end_date, f.start_date) >= :today
                 ORDER BY type, link_id
                """)
                .param("today", today)
                .query((rs, i) -> new Target(TargetType.valueOf(rs.getString("type")), rs.getLong("link_id"), rs.getString("url")))
                .list();
    }

    public void record(Target target, boolean alive, int status, LocalDateTime at) {
        String table = target.type() == TargetType.CONTEST ? "contest_link" : "festival_link";
        jdbc.sql("UPDATE " + table + """
                 SET last_checked_at = :at, last_status = :status,
                     fail_count = CASE WHEN :alive THEN 0 ELSE fail_count + 1 END
                 WHERE id = :id
                """)
                .param("at", at).param("status", status).param("alive", alive).param("id", target.linkId())
                .update();
    }

    /** 마지막 점검에서 실패한 링크. 오래 실패한 것부터. */
    public List<DeadLink> dead(LocalDate today) {
        return jdbc.sql("""
                SELECT 'CONTEST' AS target_type, c.id AS target_id, c.title AS title, l.url, l.kind,
                       l.last_status, l.fail_count, l.last_checked_at
                  FROM contest_link l JOIN contest c ON c.id = l.contest_id
                 WHERE l.fail_count > 0 AND c.hidden_at IS NULL AND c.apply_end_date >= :today
                UNION ALL
                SELECT 'FESTIVAL', f.id, f.name, l.url, l.kind, l.last_status, l.fail_count, l.last_checked_at
                  FROM festival_link l JOIN festival f ON f.id = l.festival_id
                 WHERE l.fail_count > 0 AND f.hidden_at IS NULL AND COALESCE(f.end_date, f.start_date) >= :today
                 ORDER BY fail_count DESC, target_type, target_id
                 LIMIT 500
                """)
                .param("today", today)
                .query((rs, i) -> new DeadLink(TargetType.valueOf(rs.getString("target_type")), rs.getLong("target_id"),
                        rs.getString("title"), rs.getString("url"), rs.getString("kind"),
                        (Integer) rs.getObject("last_status"), rs.getInt("fail_count"),
                        rs.getObject("last_checked_at", LocalDateTime.class)))
                .list();
    }
}
