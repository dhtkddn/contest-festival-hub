package kr.yeollimpyo.admin.infra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import kr.yeollimpyo.admin.application.AdminInputs.ContestInput;
import kr.yeollimpyo.admin.application.AdminInputs.ContestLinkInput;
import kr.yeollimpyo.admin.application.AdminInputs.FestivalInput;
import kr.yeollimpyo.admin.application.AdminInputs.FestivalLinkInput;
import kr.yeollimpyo.admin.application.AdminInputs.ScheduleInput;
import kr.yeollimpyo.contest.domain.ContestLinkKind;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.ScheduleKind;
import kr.yeollimpyo.contest.domain.ScheduleMethod;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import kr.yeollimpyo.festival.domain.FestivalLinkKind;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** 관리자의 공모전·축제 쓰기와 숨김 포함 조회. 공개 조회(ContestQueryRepository 등)와 달리 숨긴 것도 보인다. */
@Repository
public class AdminContentRepository {

    public record Row(long id, String title, @Nullable String sub, LocalDate date, boolean hidden, boolean sample,
                      LocalDateTime updatedAt) {}

    public record Page(List<Row> items, long total) {}

    private final JdbcClient jdbc;

    public AdminContentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---- 공모전

    public Page contests(@Nullable String q, int page, int size) {
        String like = like(q);
        long total = jdbc.sql("SELECT COUNT(*) FROM contest WHERE (:q IS NULL OR title LIKE :q OR host_name LIKE :q)")
                .param("q", like).query(Long.class).single();
        List<Row> items = jdbc.sql("""
                SELECT id, title, host_name AS sub, apply_end_date AS date, hidden_at IS NOT NULL AS hidden,
                       is_sample AS sample, updated_at
                FROM contest WHERE (:q IS NULL OR title LIKE :q OR host_name LIKE :q)
                ORDER BY id DESC LIMIT :size OFFSET :offset""")
                .param("q", like).param("size", size).param("offset", (long) page * size).query(Row.class).list();
        return new Page(items, total);
    }

    public boolean contestExists(long id) {
        return jdbc.sql("SELECT COUNT(*) FROM contest WHERE id = ?").param(id).query(Long.class).single() > 0;
    }

    public long insertContest(ContestInput c, String by) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        contestParams(jdbc.sql("""
                INSERT INTO contest (title, host_name, organizer_name, team_min, team_max, recruit_count, progress_mode,
                    apply_start, apply_end_date, apply_end_time, first_come, age_min, age_max, region_restriction_text,
                    affiliation_restricted, affiliation_text, eligibility_raw, total_prize_krw, benefits, apply_method,
                    entry_fee, internal_note, source_url, last_verified_on, is_sample, created_by, updated_by)
                VALUES (:title, :host, :organizer, :teamMin, :teamMax, :recruit, :progress,
                    :applyStart, :endDate, :endTime, :firstCome, :ageMin, :ageMax, :regionText,
                    :affRestricted, :affText, :eligibility, :prize, :benefits, :method,
                    :fee, :note, :source, :verified, FALSE, :by, :by)"""), c, by).update(keys);
        long id = keys.getKey().longValue();
        insertContestChildren(id, c);
        return id;
    }

    public void updateContest(long id, ContestInput c, String by) {
        contestParams(jdbc.sql("""
                UPDATE contest SET title = :title, host_name = :host, organizer_name = :organizer, team_min = :teamMin,
                    team_max = :teamMax, recruit_count = :recruit, progress_mode = :progress, apply_start = :applyStart,
                    apply_end_date = :endDate, apply_end_time = :endTime, first_come = :firstCome, age_min = :ageMin,
                    age_max = :ageMax, region_restriction_text = :regionText, affiliation_restricted = :affRestricted,
                    affiliation_text = :affText, eligibility_raw = :eligibility, total_prize_krw = :prize,
                    benefits = :benefits, apply_method = :method, entry_fee = :fee, internal_note = :note,
                    source_url = :source, last_verified_on = :verified, updated_by = :by
                WHERE id = :id"""), c, by).param("id", id).update();
        Map<String, LinkState> kept = linkStates("contest_link", "contest_id", id);
        for (String table : List.of("contest_category", "contest_target", "contest_participation", "contest_host_type",
                "contest_region_restriction", "contest_schedule", "contest_link")) {
            jdbc.sql("DELETE FROM " + table + " WHERE contest_id = ?").param(id).update();
        }
        insertContestChildren(id, c);
        restoreLinkStates("contest_link", "contest_id", id, kept);
    }

    private static JdbcClient.StatementSpec contestParams(JdbcClient.StatementSpec spec, ContestInput c, String by) {
        return spec.param("title", c.title().strip())
                .param("host", c.hostName().strip())
                .param("organizer", text(c.organizerName()))
                .param("teamMin", c.teamMin())
                .param("teamMax", c.teamMax())
                .param("recruit", c.recruitCount())
                .param("progress", c.progressMode() == null ? null : c.progressMode().name())
                .param("applyStart", c.applyStart() == null ? null : c.applyStart().atStartOfDay())
                .param("endDate", c.applyEndDate())
                .param("endTime", c.applyEndTime())
                .param("firstCome", c.firstCome())
                .param("ageMin", c.ageMin())
                .param("ageMax", c.ageMax())
                .param("regionText", text(c.regionRestrictionText()))
                .param("affRestricted", c.affiliationRestricted())
                .param("affText", text(c.affiliationText()))
                .param("eligibility", text(c.eligibilityRaw()))
                .param("prize", c.totalPrizeKrw())
                .param("benefits", text(c.benefits()))
                .param("method", text(c.applyMethod()))
                .param("fee", text(c.entryFee()))
                .param("note", text(c.internalNote()))
                .param("source", text(c.sourceUrl()))
                .param("verified", c.lastVerifiedOn())
                .param("by", by);
    }

    private void insertContestChildren(long id, ContestInput c) {
        c.categoryIds().stream().distinct().forEach(categoryId -> jdbc.sql(
                "INSERT INTO contest_category (contest_id, category_id) VALUES (?, ?)").params(id, categoryId).update());
        c.targets().forEach(t -> jdbc.sql("INSERT INTO contest_target (contest_id, school_level) VALUES (?, ?)")
                .params(id, t.name()).update());
        c.participation().forEach(p -> jdbc.sql("INSERT INTO contest_participation (contest_id, type) VALUES (?, ?)")
                .params(id, p.name()).update());
        c.hostTypes().forEach(h -> jdbc.sql("INSERT INTO contest_host_type (contest_id, host_type) VALUES (?, ?)")
                .params(id, h.name()).update());
        c.regionCodes().stream().distinct().forEach(code -> jdbc.sql(
                "INSERT INTO contest_region_restriction (contest_id, region_code) VALUES (?, ?)").params(id, code).update());
        int order = 0;
        for (ScheduleInput s : c.schedules()) {
            jdbc.sql("""
                    INSERT INTO contest_schedule (contest_id, kind, label, start_date, end_date, at_time, method,
                        method_text, place, memo, sort_order) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                    .params(id, s.kind().name(), s.label().strip(), s.startDate(), s.endDate(), s.atTime(),
                            s.method() == null ? null : s.method().name(), text(s.methodText()), text(s.place()), text(s.memo()), ++order)
                    .update();
        }
        for (ContestLinkInput link : c.links()) {
            jdbc.sql("INSERT INTO contest_link (contest_id, url, kind, is_primary) VALUES (?, ?, ?, ?)")
                    .params(id, link.url().strip(), link.kind().name(), link.primary()).update();
        }
    }

    public Optional<ContestInput> findContest(long id) {
        return jdbc.sql("SELECT * FROM contest WHERE id = ?").param(id).query((rs, i) -> {
            LocalDateTime applyStart = rs.getObject("apply_start", LocalDateTime.class);
            String progress = rs.getString("progress_mode");
            return new ContestInput(rs.getString("title"), rs.getString("host_name"), rs.getString("organizer_name"),
                    applyStart == null ? null : applyStart.toLocalDate(), rs.getObject("apply_end_date", LocalDate.class),
                    rs.getObject("apply_end_time", LocalTime.class), rs.getBoolean("first_come"),
                    jdbc.sql("SELECT category_id FROM contest_category WHERE contest_id = ? ORDER BY category_id")
                            .param(id).query(Long.class).list(),
                    enums(id, "contest_target", "school_level", SchoolLevel.class),
                    enums(id, "contest_participation", "type", ParticipationType.class),
                    enums(id, "contest_host_type", "host_type", HostType.class),
                    progress == null ? null : ProgressMode.valueOf(progress),
                    rs.getObject("team_min", Integer.class), rs.getObject("team_max", Integer.class),
                    rs.getObject("recruit_count", Integer.class), rs.getObject("age_min", Integer.class),
                    rs.getObject("age_max", Integer.class), rs.getString("region_restriction_text"),
                    jdbc.sql("SELECT region_code FROM contest_region_restriction WHERE contest_id = ? ORDER BY region_code")
                            .param(id).query(String.class).list(),
                    rs.getBoolean("affiliation_restricted"), rs.getString("affiliation_text"),
                    rs.getString("eligibility_raw"), rs.getObject("total_prize_krw", Long.class),
                    rs.getString("benefits"), rs.getString("apply_method"), rs.getString("entry_fee"),
                    rs.getString("internal_note"), rs.getString("source_url"),
                    rs.getObject("last_verified_on", LocalDate.class),
                    jdbc.sql("SELECT url, kind, is_primary FROM contest_link WHERE contest_id = ? ORDER BY id").param(id)
                            .query((l, n) -> new ContestLinkInput(l.getString("url"),
                                    ContestLinkKind.valueOf(l.getString("kind")), l.getBoolean("is_primary"))).list(),
                    jdbc.sql("SELECT * FROM contest_schedule WHERE contest_id = ? ORDER BY sort_order").param(id)
                            .query((s, n) -> new ScheduleInput(ScheduleKind.valueOf(s.getString("kind")),
                                    s.getString("label"), s.getObject("start_date", LocalDate.class),
                                    s.getObject("end_date", LocalDate.class), s.getObject("at_time", LocalTime.class),
                                    s.getString("method") == null ? null : ScheduleMethod.valueOf(s.getString("method")),
                                    s.getString("method_text"), s.getString("place"), s.getString("memo"))).list());
        }).optional();
    }

    private <E extends Enum<E>> Set<E> enums(long contestId, String table, String column, Class<E> type) {
        Function<String, E> parse = name -> Enum.valueOf(type, name);
        List<E> values = jdbc.sql("SELECT " + column + " FROM " + table + " WHERE contest_id = ?").param(contestId)
                .query(String.class).list().stream().map(parse).toList();
        return values.isEmpty() ? EnumSet.noneOf(type) : EnumSet.copyOf(values);
    }

    // ---- 축제

    public Page festivals(@Nullable String q, int page, int size) {
        String like = like(q);
        long total = jdbc.sql("SELECT COUNT(*) FROM festival WHERE (:q IS NULL OR name LIKE :q OR place LIKE :q)")
                .param("q", like).query(Long.class).single();
        List<Row> items = jdbc.sql("""
                SELECT id, name AS title, place AS sub, start_date AS date, hidden_at IS NOT NULL AS hidden,
                       is_sample AS sample, updated_at
                FROM festival WHERE (:q IS NULL OR name LIKE :q OR place LIKE :q)
                ORDER BY id DESC LIMIT :size OFFSET :offset""")
                .param("q", like).param("size", size).param("offset", (long) page * size).query(Row.class).list();
        return new Page(items, total);
    }

    public boolean festivalExists(long id) {
        return jdbc.sql("SELECT COUNT(*) FROM festival WHERE id = ?").param(id).query(Long.class).single() > 0;
    }

    public long insertFestival(FestivalInput f, String by) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        festivalParams(jdbc.sql("""
                INSERT INTO festival (name, sido_code, sigungu_code, place, road_address, jibun_address, latitude,
                    longitude, start_date, end_date, opening_hours, fee, contact, organizer, note, source, source_url,
                    last_verified_on, created_by, updated_by)
                VALUES (:name, :sido, :sigungu, :place, :road, :jibun, :lat, :lng, :start, :end, :hours, :fee,
                    :contact, :organizer, :note, 'ADMIN', :sourceUrl, :verified, :by, :by)"""), f, by).update(keys);
        long id = keys.getKey().longValue();
        insertFestivalLinks(id, f);
        return id;
    }

    public void updateFestival(long id, FestivalInput f, String by) {
        festivalParams(jdbc.sql("""
                UPDATE festival SET name = :name,
                    sigungu_name = CASE WHEN :sigungu IS NULL AND sido_code = :sido THEN sigungu_name ELSE NULL END,
                    sido_code = :sido, sigungu_code = :sigungu,
                    place = :place, road_address = :road, jibun_address = :jibun, latitude = :lat, longitude = :lng,
                    start_date = :start, end_date = :end, opening_hours = :hours, fee = :fee, contact = :contact,
                    organizer = :organizer, note = :note, source_url = :sourceUrl, last_verified_on = :verified,
                    updated_by = :by
                WHERE id = :id"""), f, by).param("id", id).update();
        Map<String, LinkState> kept = linkStates("festival_link", "festival_id", id);
        jdbc.sql("DELETE FROM festival_link WHERE festival_id = ?").param(id).update();
        insertFestivalLinks(id, f);
        restoreLinkStates("festival_link", "festival_id", id, kept);
    }

    // ---- 링크의 확인일·점검 기록 (수정은 링크를 지웠다 다시 넣으므로, 주소가 그대로인 링크의 기록은 옮겨 준다)

    private record LinkState(@Nullable LocalDate verifiedOn, @Nullable LocalDateTime lastCheckedAt,
                             @Nullable Integer lastStatus, int failCount) {}

    /** @param table, owner 코드에서만 넘긴다 */
    private Map<String, LinkState> linkStates(String table, String owner, long id) {
        Map<String, LinkState> states = new HashMap<>();
        jdbc.sql("SELECT url, verified_on, last_checked_at, last_status, fail_count FROM " + table + " WHERE " + owner + " = ?")
                .param(id)
                .query(rs -> {
                    states.put(rs.getString("url"), new LinkState(rs.getObject("verified_on", LocalDate.class),
                            rs.getObject("last_checked_at", LocalDateTime.class), (Integer) rs.getObject("last_status"),
                            rs.getInt("fail_count")));
                });
        return states;
    }

    private void restoreLinkStates(String table, String owner, long id, Map<String, LinkState> states) {
        states.forEach((url, st) -> jdbc.sql("UPDATE " + table
                        + " SET verified_on = ?, last_checked_at = ?, last_status = ?, fail_count = ? WHERE " + owner + " = ? AND url = ?")
                .params(st.verifiedOn(), st.lastCheckedAt(), st.lastStatus(), st.failCount(), id, url).update());
    }

    /** 빈칸만 있는 글자는 모르는 값으로 본다(null). */
    private static @Nullable String text(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static JdbcClient.StatementSpec festivalParams(JdbcClient.StatementSpec spec, FestivalInput f, String by) {
        return spec.param("name", f.name().strip()).param("sido", f.sidoCode()).param("sigungu", f.sigunguCode())
                .param("place", text(f.place())).param("road", text(f.roadAddress())).param("jibun", text(f.jibunAddress()))
                .param("lat", f.latitude()).param("lng", f.longitude()).param("start", f.startDate())
                .param("end", f.endDate()).param("hours", text(f.openingHours())).param("fee", text(f.fee()))
                .param("contact", text(f.contact())).param("organizer", text(f.organizer())).param("note", text(f.note()))
                .param("sourceUrl", text(f.sourceUrl())).param("verified", f.lastVerifiedOn()).param("by", by);
    }

    private void insertFestivalLinks(long id, FestivalInput f) {
        for (FestivalLinkInput link : f.links()) {
            jdbc.sql("INSERT INTO festival_link (festival_id, url, kind, is_primary) VALUES (?, ?, ?, ?)")
                    .params(id, link.url().strip(), link.kind().name(), link.primary()).update();
        }
    }

    public Optional<FestivalInput> findFestival(long id) {
        return jdbc.sql("SELECT * FROM festival WHERE id = ?").param(id).query((rs, i) -> new FestivalInput(
                rs.getString("name"), rs.getString("sido_code"), rs.getString("sigungu_code"), rs.getString("place"),
                rs.getString("road_address"), rs.getString("jibun_address"), rs.getObject("latitude", BigDecimal.class),
                rs.getObject("longitude", BigDecimal.class), rs.getObject("start_date", LocalDate.class),
                rs.getObject("end_date", LocalDate.class), rs.getString("opening_hours"), rs.getString("fee"),
                rs.getString("contact"), rs.getString("organizer"), rs.getString("note"), rs.getString("source_url"),
                rs.getObject("last_verified_on", LocalDate.class),
                jdbc.sql("SELECT url, kind, is_primary FROM festival_link WHERE festival_id = ? ORDER BY id").param(id)
                        .query((l, n) -> new FestivalLinkInput(l.getString("url"),
                                FestivalLinkKind.valueOf(l.getString("kind")), l.getBoolean("is_primary"))).list()))
                .optional();
    }

    // ---- 숨김

    /** @param table contest 또는 festival(코드에서만 넘긴다) */
    public void setHidden(String table, long id, boolean hidden, LocalDateTime now, String by) {
        jdbc.sql("UPDATE " + table + " SET hidden_at = ?, updated_by = ? WHERE id = ?")
                .params(hidden ? now : null, by, id).update();
    }

    public boolean isHidden(String table, long id) {
        return jdbc.sql("SELECT hidden_at IS NOT NULL FROM " + table + " WHERE id = ?").param(id)
                .query(Boolean.class).single();
    }

    private static @Nullable String like(@Nullable String q) {
        if (q == null || q.isBlank()) return null;
        return "%" + q.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
