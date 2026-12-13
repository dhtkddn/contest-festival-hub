package kr.yeollimpyo.importer;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import kr.yeollimpyo.common.web.WebUrls;
import kr.yeollimpyo.importer.sheet.ContestRow;
import kr.yeollimpyo.importer.sheet.ContestRowMapper;
import kr.yeollimpyo.importer.sheet.FestivalRow;
import kr.yeollimpyo.importer.sheet.FestivalRowMapper;
import kr.yeollimpyo.importer.sheet.RegionMatcher;
import kr.yeollimpyo.importer.sheet.RegionRef;
import kr.yeollimpyo.importer.sheet.ScheduleRow;
import kr.yeollimpyo.importer.sheet.SheetFormatException;
import kr.yeollimpyo.importer.sheet.ScheduleRowMapper;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * data/initial 의 시트 CSV를 DB에 넣는다(docs/data-mapping.md).
 * 여러 번 돌려도 같은 결과가 되도록 이미 있는 행(import_key, source_key)은 건너뛴다.
 * 한 번에 한 트랜잭션: 중간에 형식 오류가 나면 아무것도 들어가지 않는다.
 */
@Component
public class InitialDataImporter {

    static final String CATEGORIES = "categories.csv";
    static final String CONTESTS = "contests.csv";
    static final String SCHEDULES = "contest_schedules.csv";
    static final String FESTIVALS = "festivals.csv";
    static final String IMPORTED_BY = "import:sheet";

    private final JdbcClient jdbc;
    private final ContestWriter contestWriter;

    public InitialDataImporter(JdbcClient jdbc, ContestWriter contestWriter) {
        this.jdbc = jdbc;
        this.contestWriter = contestWriter;
    }

    @Transactional
    public ImportReport importAll(Path dir) {
        List<String> warnings = new ArrayList<>();
        RegionMatcher regions = new RegionMatcher(loadRegions());

        int categories = importCategories(readCsv(dir.resolve(CATEGORIES)));
        Map<String, Long> categoryIdByName = loadSubCategoryIds();

        Map<String, Long> insertedContestIds = new HashMap<>();
        int contestsSkipped = 0;
        ContestRowMapper contestMapper = new ContestRowMapper(regions);
        for (Map<String, String> raw : readCsv(dir.resolve(CONTESTS))) {
            ContestRow row = contestMapper.map(raw);
            warnings.addAll(row.warnings());
            String key = "sheet:" + row.sheetId();
            if (existsContest(key)) {
                contestsSkipped++;
                continue;
            }
            insertedContestIds.put(row.sheetId(), contestWriter.insert(key, row, categoryIdByName, false, warnings));
        }

        int schedules = 0;
        Map<String, Integer> orderByContest = new HashMap<>();
        ScheduleRowMapper scheduleMapper = new ScheduleRowMapper();
        for (Map<String, String> raw : readCsv(dir.resolve(SCHEDULES))) {
            ScheduleRow row = scheduleMapper.map(raw);
            Long contestId = insertedContestIds.get(row.contestSheetId());
            if (contestId == null) continue; // 이미 있던 공모전의 일정은 그대로 둔다
            int order = orderByContest.merge(row.contestSheetId(), 1, Integer::sum);
            insertSchedule(contestId, row, order);
            schedules++;
        }

        int festivals = 0;
        int festivalsSkipped = 0;
        FestivalRowMapper festivalMapper = new FestivalRowMapper(regions);
        for (Map<String, String> raw : readCsv(dir.resolve(FESTIVALS))) {
            FestivalRow row = festivalMapper.map(raw);
            if (existsFestival(row.sourceKey())) {
                festivalsSkipped++;
                continue;
            }
            if (row.sigunguName() != null && row.sigunguCode() == null) {
                warnings.add("축제 '" + row.name() + "'의 시군구 '" + row.sigunguName()
                        + "'를 시군구 목록에서 찾지 못해 이름만 넣었습니다");
            }
            insertFestival(row);
            festivals++;
        }

        return new ImportReport(categories, insertedContestIds.size(), contestsSkipped, schedules, festivals,
                festivalsSkipped, warnings);
    }

    /**
     * 관리자의 공모전 CSV 일괄 등록. 형식은 초기 데이터의 contests.csv와 같다.
     * 한 행이라도 읽지 못하면 아무것도 넣지 않는다. dryRun이면 검사 결과만 돌려준다.
     *
     * @param applied 실제로 넣었는지
     */
    public record ContestCsvReport(int total, int added, int existing, List<String> warnings, List<String> errors,
                                   boolean applied) {}

    static final List<String> CONTEST_REQUIRED_COLUMNS = List.of("공모전 ID", "공모전명", "접수 마감", "주최");

    @Transactional
    public ContestCsvReport importContestCsv(String csv, boolean dryRun, String importedBy) {
        List<Map<String, String>> raws;
        try {
            raws = parseCsv(csv);
        } catch (SheetFormatException e) {
            return new ContestCsvReport(0, 0, 0, List.of(), List.of(e.getMessage()), false);
        }
        if (raws.isEmpty()) {
            return new ContestCsvReport(0, 0, 0, List.of(), List.of("넣을 행이 없습니다."), false);
        }
        List<String> missing = CONTEST_REQUIRED_COLUMNS.stream().filter(c -> !raws.getFirst().containsKey(c)).toList();
        if (!missing.isEmpty()) {
            return new ContestCsvReport(raws.size(), 0, 0, List.of(),
                    List.of("공모전 CSV가 아닙니다. 없는 열: " + String.join(", ", missing)), false);
        }
        ContestRowMapper mapper = new ContestRowMapper(new RegionMatcher(loadRegions()));
        Map<String, Long> categoryIdByName = loadSubCategoryIds();
        List<String> warnings = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Map<String, ContestRow> fresh = new java.util.LinkedHashMap<>();
        int existing = 0;
        for (int i = 0; i < raws.size(); i++) {
            try {
                ContestRow row = mapper.map(raws.get(i));
                String key = "sheet:" + row.sheetId();
                // 관리자 화면의 등록과 같은 규칙: 링크는 http·https만(신청 단추에 그대로 쓰인다)
                String badUrl = java.util.stream.Stream.concat(row.links().stream().map(l -> l.url()),
                                java.util.stream.Stream.ofNullable(row.sourceUrl()))
                        .map(WebUrls::problem).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                if (badUrl != null) {
                    errors.add((i + 2) + "행: " + badUrl);
                } else if (fresh.containsKey(key)) {
                    errors.add((i + 2) + "행: 공모전 ID '" + row.sheetId() + "'가 파일 안에서 겹칩니다");
                } else if (existsContest(key)) {
                    existing++;
                } else {
                    fresh.put(key, row);
                    warnings.addAll(row.warnings());
                    row.categoryNames().stream().filter(n -> !categoryIdByName.containsKey(n))
                            .forEach(n -> warnings.add(row.sheetId() + " 분야 '" + n + "'가 분류표에 없어 연결하지 않습니다"));
                }
            } catch (RuntimeException e) {
                errors.add((i + 2) + "행: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            }
        }
        boolean apply = !dryRun && errors.isEmpty();
        if (apply) {
            List<String> ignored = new ArrayList<>(); // 분야 경고는 위에서 이미 모았다
            fresh.forEach((key, row) -> contestWriter.insert(key, row, categoryIdByName, false, ignored, importedBy));
        }
        return new ContestCsvReport(raws.size(), fresh.size(), existing, warnings, errors, apply);
    }

    // --- 분야 ---

    private int importCategories(List<Map<String, String>> rows) {
        int inserted = 0;
        Map<String, Long> parentIds = new HashMap<>();
        int parentOrder = 0;
        for (Map<String, String> row : rows) {
            String parentName = row.get("대분류").strip();
            Long parentId = parentIds.get(parentName);
            if (parentId == null) {
                parentOrder++;
                Optional<Long> existing = jdbc.sql("SELECT id FROM category WHERE parent_id IS NULL AND name = ?")
                        .param(parentName).query(Long.class).optional();
                if (existing.isPresent()) {
                    parentId = existing.get();
                } else {
                    parentId = insertCategory(null, null, parentName, null, parentOrder * 100);
                    inserted++;
                }
                parentIds.put(parentName, parentId);
            }
            String code = row.get("분야 ID").strip();
            boolean exists = jdbc.sql("SELECT COUNT(*) FROM category WHERE code = ?").param(code)
                    .query(Long.class).single() > 0;
            if (!exists) {
                insertCategory(parentId, code, row.get("소분류").strip(), row.get("이런 공모전이 해당"),
                        Integer.parseInt(code.substring(1)));
                inserted++;
            }
        }
        return inserted;
    }

    private long insertCategory(Long parentId, String code, String name, String description, int sortOrder) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO category (parent_id, code, name, description, sort_order) VALUES (?, ?, ?, ?, ?)")
                .params(parentId, code, name, description, sortOrder)
                .update(keys);
        return keys.getKey().longValue();
    }

    Map<String, Long> loadSubCategoryIds() {
        Map<String, Long> ids = new HashMap<>();
        jdbc.sql("SELECT id, name FROM category WHERE parent_id IS NOT NULL")
                .query((rs, n) -> ids.put(rs.getString("name"), rs.getLong("id")))
                .list();
        return ids;
    }

    // --- 지역 ---

    List<RegionRef> loadRegions() {
        return jdbc.sql("SELECT code, parent_code, name, short_name, former_names FROM region")
                .query((rs, n) -> new RegionRef(rs.getString("code"), rs.getString("parent_code"), rs.getString("name"),
                        rs.getString("short_name"), rs.getString("former_names")))
                .list();
    }

    // --- 공모전 ---

    private boolean existsContest(String importKey) {
        return jdbc.sql("SELECT COUNT(*) FROM contest WHERE import_key = ?").param(importKey)
                .query(Long.class).single() > 0;
    }

    private void insertSchedule(long contestId, ScheduleRow s, int order) {
        jdbc.sql("""
                INSERT INTO contest_schedule (contest_id, kind, label, start_date, end_date, at_time,
                    method, method_text, place, memo, sort_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(contestId, s.kind().name(), s.label(), s.startDate(), s.endDate(), s.atTime(),
                        s.method() == null ? null : s.method().name(), s.methodText(), s.place(), s.memo(), order)
                .update();
    }

    // --- 축제 ---

    private boolean existsFestival(String sourceKey) {
        return jdbc.sql("SELECT COUNT(*) FROM festival WHERE source = 'SHEET' AND source_key = ?").param(sourceKey)
                .query(Long.class).single() > 0;
    }

    private void insertFestival(FestivalRow f) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO festival (name, sido_code, sigungu_code, sigungu_name, place, start_date, end_date,
                    note, source, source_url, source_key, created_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'SHEET', ?, ?, ?, ?)""")
                .params(f.name(), f.sidoCode(), f.sigunguCode(), f.sigunguName(), f.place(), f.startDate(),
                        f.endDate(), f.note(), f.sourceUrl(), f.sourceKey(), IMPORTED_BY, IMPORTED_BY)
                .update(keys);
        if (f.linkUrl() != null) {
            jdbc.sql("INSERT INTO festival_link (festival_id, url, kind, is_primary) VALUES (?, ?, ?, TRUE)")
                    .params(keys.getKey().longValue(), f.linkUrl(), f.linkKind().name())
                    .update();
        }
    }

    // --- CSV ---

    static List<Map<String, String>> readCsv(Path file) {
        try {
            return parseCsv(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("시트 파일을 읽지 못했습니다: " + file.toAbsolutePath(), e);
        }
    }

    static List<Map<String, String>> parseCsv(String content) {
        try {
            if (content.startsWith("﻿")) content = content.substring(1); // 엑셀이 붙이는 BOM
            CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
            List<Map<String, String>> rows = new ArrayList<>();
            try (Reader reader = new StringReader(content); CSVParser parser = format.parse(reader)) {
                for (CSVRecord record : parser) {
                    rows.add(new LinkedHashMap<>(record.toMap()));
                }
            }
            return rows;
        } catch (IOException | IllegalArgumentException e) {
            throw new SheetFormatException("CSV 형식이 올바르지 않습니다: " + e.getMessage());
        }
    }
}
