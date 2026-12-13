package kr.yeollimpyo.sample;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import kr.yeollimpyo.common.config.AppProperties;
import kr.yeollimpyo.importer.ContestWriter;
import kr.yeollimpyo.importer.sheet.ContestRow;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 견본 공모전과 견본 축제를 DB에 넣는다. prod에서는 거부한다. import_key가 sample:S1.. 이라 다시 돌려도 중복되지 않는다. */
@Service
public class SampleDataService {

    private static final List<String> FESTIVAL_THEMES =
            List.of("빛", "눈꽃", "겨울", "전통시장", "해맞이", "음악", "책", "봄꽃", "먹거리", "등불");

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

    /**
     * 견본 축제. 지도의 색 단계와 시군구 화면을 확인하려고 지역마다 수가 고르지 않게 만든다.
     * 주소·좌표·링크는 만들지 않는다(가짜 값이 진짜처럼 보이면 안 된다). source_key가 sample:F1.. 이라 다시 돌려도 늘지 않는다.
     *
     * @return 새로 넣은 건수
     */
    @Transactional
    public int generateFestivals(int count, long seed) {
        SampleGuard.check(props.environment());

        record Sigungu(String code, String sido, String name) {}
        List<Sigungu> all = jdbc.sql("SELECT code, parent_code, name FROM region WHERE level = 'SIGUNGU' ORDER BY code")
                .query((rs, n) -> new Sigungu(rs.getString("code"), rs.getString("parent_code"), rs.getString("name")))
                .list();
        if (all.isEmpty()) throw new IllegalStateException("시군구 목록이 없습니다.");

        Random r = new Random(seed);
        LocalDate today = LocalDate.now(clock);
        int inserted = 0;
        for (int i = 1; i <= count; i++) {
            // 앞쪽 코드(서울, 부산 등)에 더 몰리게 해서 지역 간 차이를 만든다
            Sigungu g = all.get((int) (Math.pow(r.nextDouble(), 1.6) * all.size()));
            LocalDate start = today.plusDays(r.nextInt(86) - 10);
            LocalDate end = r.nextInt(12) == 0 ? null : start.plusDays(r.nextInt(20));
            boolean sigunguKnown = r.nextInt(15) != 0;
            String name = "[견본] " + g.name() + " " + FESTIVAL_THEMES.get(r.nextInt(FESTIVAL_THEMES.size())) + " 축제 " + i;
            String key = "sample:F" + i;
            boolean exists = jdbc.sql("SELECT COUNT(*) FROM festival WHERE source = 'SAMPLE' AND source_key = ?")
                    .param(key).query(Long.class).single() > 0;
            if (exists) continue;
            jdbc.sql("""
                    INSERT INTO festival (name, sido_code, sigungu_code, place, start_date, end_date, note,
                        source, source_key, is_sample, created_by, updated_by)
                    VALUES (?, ?, ?, '[견본] 장소', ?, ?, '화면 확인용 견본입니다. 실제 축제가 아닙니다.',
                        'SAMPLE', ?, TRUE, 'sample', 'sample')""")
                    .params(name, g.sido(), sigunguKnown ? g.code() : null, start, end, key)
                    .update();
            inserted++;
        }
        return inserted;
    }
}
