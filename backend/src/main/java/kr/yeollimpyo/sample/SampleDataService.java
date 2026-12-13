package kr.yeollimpyo.sample;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import kr.yeollimpyo.common.config.AppProperties;
import kr.yeollimpyo.importer.ContestWriter;
import kr.yeollimpyo.importer.sheet.ContestRow;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 견본 공모전을 DB에 넣는다. prod에서는 거부한다. import_key가 sample:S1.. 이라 다시 돌려도 중복되지 않는다. */
@Service
public class SampleDataService {

    private final JdbcClient jdbc;
    private final ContestWriter writer;
    private final Clock clock;
    private final AppProperties props;

    public SampleDataService(JdbcClient jdbc, ContestWriter writer, Clock clock, AppProperties props) {
        this.jdbc = jdbc;
        this.writer = writer;
        this.clock = clock;
        this.props = props;
    }

    /** @return 새로 넣은 건수 */
    @Transactional
    public int generate(int count, long seed) {
        SampleGuard.check(props.environment());

        Map<String, Long> categoryIds = new java.util.HashMap<>();
        jdbc.sql("SELECT id, name FROM category WHERE parent_id IS NOT NULL ORDER BY sort_order")
                .query((rs, n) -> categoryIds.put(rs.getString("name"), rs.getLong("id")))
                .list();
        if (categoryIds.isEmpty()) {
            throw new IllegalStateException("분야 분류가 없습니다. import-initial을 먼저 실행하세요.");
        }
        List<String> sido = jdbc.sql("SELECT code FROM region WHERE level = 'SIDO' ORDER BY code")
                .query(String.class).list();

        var generator = new SampleContestGenerator(clock, List.copyOf(categoryIds.keySet()).stream().sorted().toList(), sido);
        int inserted = 0;
        List<String> warnings = new ArrayList<>();
        for (ContestRow row : generator.generate(count, seed)) {
            String key = "sample:" + row.sheetId();
            boolean exists = jdbc.sql("SELECT COUNT(*) FROM contest WHERE import_key = ?").param(key)
                    .query(Long.class).single() > 0;
            if (exists) continue;
            writer.insert(key, row, categoryIds, true, warnings);
            inserted++;
        }
        return inserted;
    }
}
