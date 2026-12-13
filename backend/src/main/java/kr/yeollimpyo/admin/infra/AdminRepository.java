package kr.yeollimpyo.admin.infra;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 관리자 계정과 작업 기록. */
@Repository
public class AdminRepository {

    public record AdminRow(long id, String email, String passwordHash, String totpSecretEnc) {}

    public record AuditRow(long id, String adminEmail, String action, String targetType, @Nullable Long targetId,
                           @Nullable String diff, LocalDateTime at) {}

    private final JdbcClient jdbc;

    public AdminRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AdminRow> findByEmail(String email) {
        return jdbc.sql("SELECT id, email, password_hash, totp_secret_enc FROM admin_user WHERE email = ?")
                .param(email).query(AdminRow.class).optional();
    }

    public Optional<AdminRow> findById(long id) {
        return jdbc.sql("SELECT id, email, password_hash, totp_secret_enc FROM admin_user WHERE id = ?")
                .param(id).query(AdminRow.class).optional();
    }

    /** 있으면 비밀번호와 TOTP를 바꾼다(재설정). */
    public void upsert(String email, String passwordHash, String totpSecretEnc, LocalDateTime now) {
        jdbc.sql("""
                INSERT INTO admin_user (email, password_hash, totp_secret_enc, created_at) VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), totp_secret_enc = VALUES(totp_secret_enc)""")
                .params(email, passwordHash, totpSecretEnc, now).update();
    }

    public void markLogin(long id, LocalDateTime now) {
        jdbc.sql("UPDATE admin_user SET last_login_at = ? WHERE id = ?").params(now, id).update();
    }

    public void audit(long adminId, String action, String targetType, @Nullable Long targetId, @Nullable String diff,
                      LocalDateTime now) {
        jdbc.sql("INSERT INTO admin_audit_log (admin_id, action, target_type, target_id, diff, at) VALUES (?, ?, ?, ?, ?, ?)")
                .params(adminId, action, targetType, targetId, diff, now).update();
    }

    public List<AuditRow> recentAudit(int limit) {
        return jdbc.sql("""
                SELECT l.id, a.email AS admin_email, l.action, l.target_type, l.target_id, CAST(l.diff AS CHAR) AS diff, l.at
                FROM admin_audit_log l JOIN admin_user a ON a.id = l.admin_id
                ORDER BY l.id DESC LIMIT ?""")
                .param(limit).query(AuditRow.class).list();
    }
}
