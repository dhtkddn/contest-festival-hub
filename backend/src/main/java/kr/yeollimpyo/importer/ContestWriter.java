package kr.yeollimpyo.importer;

import java.util.List;
import java.util.Map;
import kr.yeollimpyo.importer.sheet.ContestRow;
import kr.yeollimpyo.importer.sheet.LinkRow;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;

/** 시트 가져오기와 견본 생성이 함께 쓰는 공모전 쓰기. */
@Component
public class ContestWriter {

    private final JdbcClient jdbc;

    public ContestWriter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 공모전 한 건과 딸린 행(분야, 대상, 참가 형태, 주최 유형, 지역 제한, 링크)을 넣고 id를 돌려준다. */
    public long insert(String key, ContestRow c, Map<String, Long> categoryIdByName, boolean sample,
            List<String> warnings) {
        return insert(key, c, categoryIdByName, sample, warnings, sample ? "sample" : InitialDataImporter.IMPORTED_BY);
    }

    /** @param by 누가 넣었는지(created_by). 관리자 CSV 등록은 "admin:번호" */
    public long insert(String key, ContestRow c, Map<String, Long> categoryIdByName, boolean sample,
            List<String> warnings, String by) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO contest (import_key, title, host_name, organizer_name, team_min, team_max, recruit_count,
                    progress_mode, apply_start, apply_end_date, apply_end_time, age_min, age_max,
                    region_restriction_text, affiliation_restricted, affiliation_text, eligibility_raw,
                    total_prize_krw, benefits, apply_method, entry_fee, internal_note, source_url,
                    last_verified_on, is_sample, created_by, updated_by)
                VALUES (:key, :title, :host, :organizer, :teamMin, :teamMax, :recruit,
                    :progress, :applyStart, :endDate, :endTime, :ageMin, :ageMax,
                    :regionText, :affRestricted, :affText, :eligibility,
                    :prize, :benefits, :method, :fee, :note, :source,
                    :verified, :sample, :by, :by)""")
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
                .param("sample", sample)
                .param("by", by)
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
}
