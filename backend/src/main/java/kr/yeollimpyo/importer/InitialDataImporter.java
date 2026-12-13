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
import kr.yeollimpyo.importer.sheet.ContestRow;
import kr.yeollimpyo.importer.sheet.ContestRowMapper;
import kr.yeollimpyo.importer.sheet.FestivalRow;
import kr.yeollimpyo.importer.sheet.FestivalRowMapper;
import kr.yeollimpyo.importer.sheet.LinkRow;
import kr.yeollimpyo.importer.sheet.RegionMatcher;
import kr.yeollimpyo.importer.sheet.RegionRef;
import kr.yeollimpyo.importer.sheet.ScheduleRow;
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

    public InitialDataImporter(JdbcClient jdbc) {
        this.jdbc = jdbc;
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
            insertedContestIds.put(row.sheetId(), insertContest(key, row, categoryIdByName, warnings));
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
                        + "' 코드는 4단계 시군구 목록에서 채웁니다");
            }
            insertFestival(row);
            festivals++;
        }

        return new ImportReport(categories, insertedContestIds.size(), contestsSkipped, schedules, festivals,
                festivalsSkipped, warnings);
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

    private Map<String, Long> loadSubCategoryIds() {
        Map<String, Long> ids = new HashMap<>();
        jdbc.sql("SELECT id, name FROM category WHERE parent_id IS NOT NULL")
                .query((rs, n) -> ids.put(rs.getString("name"), rs.getLong("id")))
                .list();
        return ids;
    }

    // --- 지역 ---

    private List<RegionRef> loadRegions() {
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

    private long insertContest(String key, ContestRow c, Map<String, Long> categoryIdByName, List<String> warnings) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO contest (import_key, title, host_name, organizer_name, team_min, team_max, recruit_count,
                    progress_mode, apply_start, apply_end_date, apply_end_time, age_min, age_max,
                    region_restriction_text, affiliation_restricted, affiliation_text, eligibility_raw,
                    total_prize_krw, benefits, apply_method, entry_fee, internal_note, source_url,
                    last_verified_on, created_by, updated_by)
                VALUES (:key, :title, :host, :organizer, :teamMin, :teamMax, :recruit,
                    :progress, :applyStart, :endDate, :endTime, :ageMin, :ageMax,
                    :regionText, :affRestricted, :affText, :eligibility,
                    :prize, :benefits, :method, :fee, :note, :source,
                    :verified, :by, :by)""")
                .param("key", key)
                .param("title", c.title())
                .param("host", c.hostName())
                .param("organizer", c.organizerName())
                .param("teamMin", c.teamMin())
                .param("teamMax", c.teamMax())
                .param("recruit", c.recruitCount())
                .param("progress", c.progressMode() == null ? null : c.progressMode().name())
                .param("applyStart", c.applyStart() == null ? null : c.applyStart().atStartOfDay())
                .param("endDate", c.applyEndDate())
                .param("endTime", c.applyEndTime())
                .param("ageMin", c.ageMin())
                .param("ageMax", c.ageMax())
                .param("regionText", c.regionRestrictionText())
                .param("affRestricted", c.affiliationRestricted())
                .param("affText", c.affiliationText())
                .param("eligibility", c.eligibilityRaw())
                .param("prize", c.totalPrizeKrw())
                .param("benefits", c.benefits())
                .param("method", c.applyMethod())
                .param("fee", c.entryFee())
                .param("note", c.internalNote())
                .param("source", c.sourceUrl())
                .param("verified", c.lastVerifiedOn())
                .param("by", IMPORTED_BY)
                .update(keys);
        long id = keys.getKey().longValue();

        for (String name : c.categoryNames()) {
            Long categoryId = categoryIdByName.get(name);
            if (categoryId == null) {
                warnings.add(c.sheetId() + " 분야 '" + name + "'가 분류표에 없어 연결하지 않았습니다");
                continue;
            }
            jdbc.sql("INSERT IGNORE INTO contest_category (contest_id, category_id) VALUES (?, ?)")
                    .params(id, categoryId).update();
        }
        c.targets().forEach(t -> jdbc.sql("INSERT INTO contest_target (contest_id, school_level) VALUES (?, ?)")
                .params(id, t.name()).update());
        c.participation().forEach(p -> jdbc.sql("INSERT INTO contest_participation (contest_id, type) VALUES (?, ?)")
                .params(id, p.name()).update());
        c.hostTypes().forEach(h -> jdbc.sql("INSERT INTO contest_host_type (contest_id, host_type) VALUES (?, ?)")
                .params(id, h.name()).update());
        c.regionCodes().stream().distinct().forEach(code -> jdbc.sql(
                        "INSERT INTO contest_region_restriction (contest_id, region_code) VALUES (?, ?)")
                .params(id, code).update());
        for (LinkRow link : c.links()) {
            jdbc.sql("INSERT INTO contest_link (contest_id, url, kind, is_primary, verified_on) VALUES (?, ?, ?, ?, ?)")
                    .params(id, link.url(), link.kind().name(), link.primary(), link.verifiedOn())
                    .update();
        }
        return id;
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
            String content = Files.readString(file, StandardCharsets.UTF_8);
            if (content.startsWith("﻿")) content = content.substring(1); // 엑셀이 붙이는 BOM
            CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
            List<Map<String, String>> rows = new ArrayList<>();
            try (Reader reader = new StringReader(content); CSVParser parser = format.parse(reader)) {
                for (CSVRecord record : parser) {
                    rows.add(new LinkedHashMap<>(record.toMap()));
                }
            }
            return rows;
        } catch (IOException e) {
            throw new IllegalStateException("시트 파일을 읽지 못했습니다: " + file.toAbsolutePath(), e);
        }
    }
}
