package kr.yeollimpyo.member.infra;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** 회원, 관심 설정, 메일 토큰. 값은 모두 ?로 묶는다. */
@Repository
public class MemberRepository {

    public record MemberRow(long id, String email, String passwordHash, @Nullable String nickname, String role,
                            @Nullable LocalDateTime emailVerifiedAt) {
        public boolean verified() {
            return emailVerifiedAt != null;
        }
    }

    public enum TokenPurpose { EMAIL_VERIFY, PASSWORD_RESET }

    private static final String SELECT = "SELECT id, email, password_hash, nickname, role, email_verified_at FROM member";

    private final JdbcClient jdbc;

    public MemberRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---- 회원 ----

    public long insert(String email, String passwordHash, LocalDateTime now) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO member (email, password_hash, created_at) VALUES (?, ?, ?)")
                .params(email, passwordHash, now).update(keys);
        long id = keys.getKey().longValue();
        jdbc.sql("INSERT INTO member_preference (member_id) VALUES (?)").param(id).update();
        return id;
    }

    public Optional<MemberRow> findByEmail(String email) {
        return jdbc.sql(SELECT + " WHERE email = ?").param(email).query(MemberRepository::row).optional();
    }

    public Optional<MemberRow> findById(long id) {
        return jdbc.sql(SELECT + " WHERE id = ?").param(id).query(MemberRepository::row).optional();
    }

    public void markVerified(long id, LocalDateTime now) {
        jdbc.sql("UPDATE member SET email_verified_at = ? WHERE id = ? AND email_verified_at IS NULL")
                .params(now, id).update();
    }

    public void updatePassword(long id, String passwordHash) {
        jdbc.sql("UPDATE member SET password_hash = ? WHERE id = ?").params(passwordHash, id).update();
    }

    /** 회원 행을 지운다. 관심 설정·토큰·찜은 외래 키(ON DELETE CASCADE)로 함께 지워진다. */
    public void delete(long id) {
        jdbc.sql("DELETE FROM member WHERE id = ?").param(id).update();
    }

    /**
     * 이메일 인증을 마치지 않은 채 오래된 가입 정보를 지운다. 딸린 설정과 토큰은 외래 키로 함께 지워진다.
     * 아직 쓸 수 있는 링크(인증·비밀번호 재설정)를 가진 가입은 남긴다. 방금 메일을 다시 받은 사람의 링크가
     * 죽지 않게 하려는 것이고, 그 링크가 끝난 뒤 다음 실행에서 지워진다.
     *
     * @return 지운 회원 수
     */
    public int deleteUnverifiedCreatedBefore(LocalDateTime cutoff, LocalDateTime now) {
        return jdbc.sql("""
                DELETE FROM member
                WHERE email_verified_at IS NULL AND created_at < ?
                  AND NOT EXISTS (SELECT 1 FROM member_token t
                                  WHERE t.member_id = member.id AND t.used_at IS NULL AND t.expires_at > ?)
                """).params(cutoff, now).update();
    }

    // ---- 내 정보 ----

    public @Nullable String schoolLevel(long id) {
        return jdbc.sql("SELECT school_level FROM member_preference WHERE member_id = ?").param(id)
                .query(String.class).optional().orElse(null);
    }

    public List<Long> interestCategoryIds(long id) {
        return jdbc.sql("SELECT category_id FROM member_interest_category WHERE member_id = ? ORDER BY category_id")
                .param(id).query(Long.class).list();
    }

    public List<String> interestRegionCodes(long id) {
        return jdbc.sql("SELECT region_code FROM member_interest_region WHERE member_id = ? ORDER BY region_code")
                .param(id).query(String.class).list();
    }

    public long countCategories(List<Long> ids) {
        if (ids.isEmpty()) return 0;
        return jdbc.sql("SELECT COUNT(*) FROM category WHERE id IN (:ids)").param("ids", ids).query(Long.class).single();
    }

    public void replaceProfile(long id, @Nullable String nickname, @Nullable String schoolLevel,
                               List<Long> categoryIds, List<String> regionCodes) {
        jdbc.sql("UPDATE member SET nickname = ? WHERE id = ?").params(nickname, id).update();
        jdbc.sql("UPDATE member_preference SET school_level = ? WHERE member_id = ?").params(schoolLevel, id).update();
        jdbc.sql("DELETE FROM member_interest_category WHERE member_id = ?").param(id).update();
        for (Long categoryId : categoryIds) {
            jdbc.sql("INSERT INTO member_interest_category (member_id, category_id) VALUES (?, ?)")
                    .params(id, categoryId).update();
        }
        jdbc.sql("DELETE FROM member_interest_region WHERE member_id = ?").param(id).update();
        for (String code : regionCodes) {
            jdbc.sql("INSERT INTO member_interest_region (member_id, region_code) VALUES (?, ?)")
                    .params(id, code).update();
        }
    }

    // ---- 메일 토큰 ----

    /** @param pendingPasswordHash 인증 메일이면 그 가입 요청의 비밀번호 해시, 아니면 null */
    public void insertToken(long memberId, TokenPurpose purpose, String tokenHash, LocalDateTime expiresAt,
                            LocalDateTime now, @Nullable String pendingPasswordHash) {
        jdbc.sql("""
                INSERT INTO member_token (member_id, purpose, token_hash, expires_at, created_at, pending_password_hash)
                VALUES (?, ?, ?, ?, ?, ?)""")
                .params(memberId, purpose.name(), tokenHash, expiresAt, now, pendingPasswordHash).update();
    }

    /** 아직 안 쓴 같은 용도의 토큰을 못 쓰게 한다(인증이 끝났을 때, 재설정 메일을 새로 보낼 때). */
    public void invalidateTokens(long memberId, TokenPurpose purpose, LocalDateTime now) {
        jdbc.sql("UPDATE member_token SET used_at = ? WHERE member_id = ? AND purpose = ? AND used_at IS NULL")
                .params(now, memberId, purpose.name()).update();
    }

    /** 가장 최근 인증 메일에 딸린 비밀번호 해시(재발송 때 이어 쓴다). */
    public Optional<String> latestPendingPasswordHash(long memberId) {
        return jdbc.sql("""
                SELECT pending_password_hash FROM member_token
                WHERE member_id = ? AND purpose = 'EMAIL_VERIFY' AND pending_password_hash IS NOT NULL
                ORDER BY id DESC LIMIT 1""").param(memberId).query(String.class).optional();
    }

    public record ConsumedToken(long memberId, @Nullable String pendingPasswordHash) {}

    /**
     * 토큰을 한 번만 쓸 수 있게 "사용함"으로 바꾸고 회원 번호를 돌려준다.
     * 조건을 UPDATE에 넣어, 같은 토큰이 동시에 두 번 와도 한 번만 성공한다.
     */
    public Optional<ConsumedToken> consumeToken(String tokenHash, TokenPurpose purpose, LocalDateTime now) {
        int updated = jdbc.sql("""
                UPDATE member_token SET used_at = ?
                WHERE token_hash = ? AND purpose = ? AND used_at IS NULL AND expires_at > ?""")
                .params(now, tokenHash, purpose.name(), now).update();
        if (updated == 0) return Optional.empty();
        return jdbc.sql("SELECT member_id, pending_password_hash FROM member_token WHERE token_hash = ?").param(tokenHash)
                .query((rs, i) -> new ConsumedToken(rs.getLong("member_id"), rs.getString("pending_password_hash")))
                .optional();
    }

    private static MemberRow row(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new MemberRow(rs.getLong("id"), rs.getString("email"), rs.getString("password_hash"),
                rs.getString("nickname"), rs.getString("role"),
                rs.getObject("email_verified_at", LocalDateTime.class));
    }
}
