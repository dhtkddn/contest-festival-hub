package kr.yeollimpyo.sample;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import kr.yeollimpyo.common.config.AppProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 부하 시험용 회원과 찜(브리프 12절: 회원 1만, 찜 10만). prod에서는 거부한다.
 * - 이메일은 load00001@loadtest.invalid 꼴이다. .invalid는 메일이 갈 수 없는 주소라 실수로도 발송되지 않는다.
 * - 비밀번호는 실행할 때 받은 값 하나를 모두가 쓴다(해시를 한 번만 계산한다). 값은 어디에도 적지 않는다.
 * - 찜은 견본 공모전에만 건다.
 */
@Service
public class LoadTestDataService {

    public static final String EMAIL_DOMAIN = "@loadtest.invalid";
    private static final int BATCH = 1000;

    public record Result(int members, int bookmarks) {}

    private final JdbcClient jdbc;
    private final JdbcTemplate template;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final AppProperties props;

    public LoadTestDataService(JdbcClient jdbc, JdbcTemplate template, PasswordEncoder encoder, Clock clock,
            AppProperties props) {
        this.jdbc = jdbc;
        this.template = template;
        this.encoder = encoder;
        this.clock = clock;
        this.props = props;
    }

    /** @return 새로 넣은 회원 수와 찜 수. 이미 있는 회원은 건드리지 않는다 */
    @Transactional
    public Result generate(int members, int bookmarksPerMember, String password, long seed) {
        SampleGuard.check(props.environment());
        if (password == null || password.length() < 12) {
            throw new IllegalArgumentException("시험용 비밀번호는 12자 이상이어야 합니다(LOADTEST_PASSWORD).");
        }
        List<Long> contests = jdbc.sql("SELECT id FROM contest WHERE is_sample = TRUE ORDER BY id")
                .query(Long.class).list();
        if (contests.size() < bookmarksPerMember) {
            throw new IllegalStateException("견본 공모전이 부족합니다. generate-samples를 먼저 실행하세요.");
        }
        Set<String> existing = Set.copyOf(jdbc.sql("SELECT email FROM member WHERE email LIKE ?")
                .param("load%" + EMAIL_DOMAIN).query(String.class).list());
        List<String> emails = new ArrayList<>();
        for (int i = 1; i <= members; i++) {
            String email = "load%05d%s".formatted(i, EMAIL_DOMAIN);
            if (!existing.contains(email)) emails.add(email);
        }
        if (emails.isEmpty()) return new Result(0, 0);

        String hash = encoder.encode(password);
        LocalDateTime now = LocalDateTime.now(clock);
        for (int from = 0; from < emails.size(); from += BATCH) {
            List<Object[]> rows = emails.subList(from, Math.min(from + BATCH, emails.size())).stream()
                    .map(e -> new Object[] {e, hash, "[시험]" + e.substring(4, 9), now, now}).toList();
            template.batchUpdate("INSERT INTO member (email, password_hash, nickname, role, email_verified_at, created_at) "
                    + "VALUES (?, ?, ?, 'USER', ?, ?)", rows);
        }

        Random r = new Random(seed);
        int bookmarks = 0;
        List<Object[]> rows = new ArrayList<>(BATCH);
        for (String email : emails) {
            long memberId = jdbc.sql("SELECT id FROM member WHERE email = ?").param(email).query(Long.class).single();
            Set<Long> picked = new LinkedHashSet<>();
            while (picked.size() < bookmarksPerMember) picked.add(contests.get(r.nextInt(contests.size())));
            for (long contestId : picked) rows.add(new Object[] {memberId, contestId, now});
            bookmarks += picked.size();
            if (rows.size() >= BATCH) flush(rows);
        }
        flush(rows);
        return new Result(emails.size(), bookmarks);
    }

    private void flush(List<Object[]> rows) {
        if (rows.isEmpty()) return;
        template.batchUpdate("INSERT INTO bookmark (member_id, target_type, target_id, created_at) VALUES (?, 'CONTEST', ?, ?)", rows);
        rows.clear();
    }
}
