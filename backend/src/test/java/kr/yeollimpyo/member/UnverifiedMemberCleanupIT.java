package kr.yeollimpyo.member;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import kr.yeollimpyo.member.application.UnverifiedMemberCleanup;
import kr.yeollimpyo.support.CapturedMails;
import kr.yeollimpyo.support.IntegrationTestContainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 이메일 인증을 마치지 않은 가입 정보는 7일 뒤에 지운다(개인정보 처리방침 3번).
 * 남의 주소로 가입을 시도하면 그 주소가 기한 없이 남던 것을 막는다.
 */
@SpringBootTest(properties = {
        "app.environment=local",
        "app.clock.fixed-instant=2026-12-13T09:00:00+09:00"
})
@Import({IntegrationTestContainers.class, CapturedMails.class})
class UnverifiedMemberCleanupIT {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 9, 0);

    @Autowired JdbcClient jdbc;
    @Autowired UnverifiedMemberCleanup cleanup;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM member").update();
    }

    private long member(String email, LocalDateTime createdAt, LocalDateTime verifiedAt) {
        jdbc.sql("INSERT INTO member (email, password_hash, created_at, email_verified_at) VALUES (?, 'x', ?, ?)")
                .params(email, createdAt, verifiedAt).update();
        long id = jdbc.sql("SELECT id FROM member WHERE email = ?").param(email).query(Long.class).single();
        jdbc.sql("INSERT INTO member_preference (member_id) VALUES (?)").param(id).update();
        jdbc.sql("INSERT INTO member_token (member_id, purpose, token_hash, expires_at, created_at) VALUES (?, 'EMAIL_VERIFY', ?, ?, ?)")
                .params(id, "h-" + id, createdAt.plusHours(24), createdAt).update();
        return id;
    }

    @Test
    void deletesOnlyUnverifiedMembersOlderThanSevenDays() {
        member("old-unverified@example.org", NOW.minusDays(7).minusSeconds(1), null);
        member("recent-unverified@example.org", NOW.minusDays(7).plusSeconds(1), null);
        member("old-verified@example.org", NOW.minusDays(400), NOW.minusDays(399));

        assertThat(cleanup.run()).isEqualTo(1);

        assertThat(jdbc.sql("SELECT email FROM member ORDER BY email").query(String.class).list())
                .containsExactly("old-verified@example.org", "recent-unverified@example.org");
        // 딸린 토큰과 설정도 함께 지워진다
        assertThat(jdbc.sql("SELECT COUNT(*) FROM member_token").query(Long.class).single()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM member_preference").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void runningAgainDeletesNothing() {
        member("old-unverified@example.org", NOW.minusDays(30), null);

        assertThat(cleanup.run()).isEqualTo(1);
        assertThat(cleanup.run()).isZero();
    }
}
