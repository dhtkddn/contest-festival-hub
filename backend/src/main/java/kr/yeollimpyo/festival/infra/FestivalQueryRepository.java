package kr.yeollimpyo.festival.infra;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import kr.yeollimpyo.festival.application.FestivalCursor;
import kr.yeollimpyo.festival.application.FestivalSearch;
import kr.yeollimpyo.festival.application.FestivalViews.FestivalLink;
import kr.yeollimpyo.festival.application.FestivalViews.RegionCount;
import kr.yeollimpyo.festival.domain.FestivalLinkKind;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 축제 조회 SQL. 지역별 집계(GROUP BY)가 중심이라 엔티티 대신 SQL을 직접 쓴다(ADR-0019).
 * 기간 조건은 {@link kr.yeollimpyo.festival.domain.FestivalPeriod}와 같은 규칙: 종료일을 모르면 시작일 하루.
 * 숨긴 축제는 모든 조회에서 뺀다.
 */
@Repository
public class FestivalQueryRepository {

    /** 목록·상세가 함께 쓰는 한 행. */
    public record FestivalRow(
            long id, String name, String sidoCode, String sidoName,
            @Nullable String sigunguCode, @Nullable String sigunguName, @Nullable String place,
            @Nullable String roadAddress, @Nullable String jibunAddress,
            @Nullable BigDecimal latitude, @Nullable BigDecimal longitude,
            LocalDate startDate, @Nullable LocalDate endDate,
            @Nullable String openingHours, @Nullable String fee, @Nullable String contact,
            @Nullable String organizer, @Nullable String note, String source, @Nullable String sourceUrl,
            @Nullable LocalDate lastVerifiedOn, boolean sample) {}

    private static final String SELECT = """
            SELECT f.id, f.name, f.sido_code, COALESCE(s.short_name, s.name) AS sido_name,
                   f.sigungu_code, COALESCE(g.name, f.sigungu_name) AS sigungu_name, f.place,
                   f.road_address, f.jibun_address, f.latitude, f.longitude, f.start_date, f.end_date,
                   f.opening_hours, f.fee, f.contact, f.organizer, f.note, f.source, f.source_url,
                   f.last_verified_on, f.is_sample
            FROM festival f
            JOIN region s ON s.code = f.sido_code
            LEFT JOIN region g ON g.code = f.sigungu_code
            """;

    private static final String VISIBLE = "f.hidden_at IS NULL";

    private final JdbcClient jdbc;

    public FestivalQueryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---- 지역별 수 ----

    public List<RegionCount> countBySido(LocalDate from, @Nullable LocalDate to) {
        Sql on = new Sql("f.sido_code = r.code AND " + VISIBLE);
        period(on, from, to);
        return jdbc.sql("""
                SELECT r.code, COALESCE(r.short_name, r.name) AS name, COUNT(f.id) AS n
                FROM region r LEFT JOIN festival f ON %s
                WHERE r.level = 'SIDO'
                GROUP BY r.code, r.short_name, r.name
                ORDER BY r.code""".formatted(on.text))
                .params(on.params)
                .query(FestivalQueryRepository::regionCount)
                .list();
    }

    public List<RegionCount> countBySigungu(String sido, LocalDate from, @Nullable LocalDate to) {
        Sql on = new Sql("f.sigungu_code = r.code AND " + VISIBLE);
        period(on, from, to);
        on.params.add(sido);
        return jdbc.sql("""
                SELECT r.code, r.name, COUNT(f.id) AS n
                FROM region r LEFT JOIN festival f ON %s
                WHERE r.level = 'SIGUNGU' AND r.parent_code = ?
                GROUP BY r.code, r.name
                ORDER BY r.code""".formatted(on.text))
                .params(on.params)
                .query(FestivalQueryRepository::regionCount)
                .list();
    }

    /** 그 시도에 있지만 시군구를 모르는 축제 수. */
    public long countWithoutSigungu(String sido, LocalDate from, @Nullable LocalDate to) {
        Sql where = new Sql(VISIBLE + " AND f.sido_code = ? AND f.sigungu_code IS NULL");
        where.params.add(sido);
        period(where, from, to);
        return count(where);
    }

    // ---- 목록 ----

    public List<FestivalRow> findPage(FestivalSearch search, @Nullable FestivalCursor after, int limit) {
        Sql where = filters(search);
        if (after != null) {
            where.and("(f.start_date > ? OR (f.start_date = ? AND f.id > ?))",
                    after.startDate(), after.startDate(), after.id());
        }
        where.params.add(limit);
        return jdbc.sql(SELECT + " WHERE " + where.text + " ORDER BY f.start_date, f.id LIMIT ?")
                .params(where.params).query(FestivalQueryRepository::row).list();
    }

    public long count(FestivalSearch search) {
        return count(filters(search));
    }

    /** 좌표가 네모 범위 안에 있는 축제. 정확한 거리는 호출한 쪽이 잰다. */
    public List<FestivalRow> findInBox(double minLat, double maxLat, double minLng, double maxLng,
                                       LocalDate from, @Nullable LocalDate to) {
        Sql where = new Sql(VISIBLE + " AND f.latitude BETWEEN ? AND ? AND f.longitude BETWEEN ? AND ?");
        where.params.addAll(List.of(minLat, maxLat, minLng, maxLng));
        period(where, from, to);
        return jdbc.sql(SELECT + " WHERE " + where.text).params(where.params)
                .query(FestivalQueryRepository::row).list();
    }

    // ---- 상세 ----

    public Optional<FestivalRow> findVisible(long id) {
        return jdbc.sql(SELECT + " WHERE " + VISIBLE + " AND f.id = ?").param(id)
                .query(FestivalQueryRepository::row).optional();
    }

    /** 번호로 여러 건. 숨긴 것은 빠진다(찜 목록용). */
    public List<FestivalRow> findVisibleByIds(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return jdbc.sql(SELECT + " WHERE " + VISIBLE + " AND f.id IN (:ids)").param("ids", ids)
                .query(FestivalQueryRepository::row).list();
    }

    public List<FestivalLink> links(long festivalId) {
        return jdbc.sql("""
                SELECT url, kind, is_primary, verified_on FROM festival_link
                WHERE festival_id = ? ORDER BY is_primary DESC, id""")
                .param(festivalId)
                .query((rs, i) -> new FestivalLink(rs.getString("url"), FestivalLinkKind.valueOf(rs.getString("kind")),
                        rs.getBoolean("is_primary"), rs.getObject("verified_on", LocalDate.class)))
                .list();
    }

    // ---- 조건 ----

    private static Sql filters(FestivalSearch s) {
        Sql where = new Sql(VISIBLE);
        if (s.sido() != null) where.and("f.sido_code = ?", s.sido());
        if (s.sigungu() != null) where.and("f.sigungu_code = ?", s.sigungu());
        period(where, s.from(), s.to());
        return where;
    }

    /** [from, to]와 하루라도 겹치는 축제. */
    private static void period(Sql sql, LocalDate from, @Nullable LocalDate to) {
        sql.and("COALESCE(f.end_date, f.start_date) >= ?", from);
        if (to != null) sql.and("f.start_date <= ?", to);
    }

    private long count(Sql where) {
        return jdbc.sql("SELECT COUNT(*) FROM festival f WHERE " + where.text).params(where.params)
                .query(Long.class).single();
    }

    private static RegionCount regionCount(ResultSet rs, int i) throws SQLException {
        return new RegionCount(rs.getString("code"), rs.getString("name"), rs.getLong("n"));
    }

    private static FestivalRow row(ResultSet rs, int i) throws SQLException {
        return new FestivalRow(
                rs.getLong("id"), rs.getString("name"), rs.getString("sido_code"), rs.getString("sido_name"),
                rs.getString("sigungu_code"), rs.getString("sigungu_name"), rs.getString("place"),
                rs.getString("road_address"), rs.getString("jibun_address"),
                rs.getBigDecimal("latitude"), rs.getBigDecimal("longitude"),
                rs.getObject("start_date", LocalDate.class), rs.getObject("end_date", LocalDate.class),
                rs.getString("opening_hours"), rs.getString("fee"), rs.getString("contact"),
                rs.getString("organizer"), rs.getString("note"), rs.getString("source"), rs.getString("source_url"),
                rs.getObject("last_verified_on", LocalDate.class), rs.getBoolean("is_sample"));
    }

    /** 조건 글과 값을 같은 순서로 모은다. 값은 항상 ?로만 넣는다(글에 이어 붙이지 않는다). */
    private static final class Sql {
        String text;
        final List<Object> params = new ArrayList<>();

        Sql(String text) {
            this.text = text;
        }

        void and(String condition, Object... values) {
            text += " AND " + condition;
            params.addAll(List.of(values));
        }
    }
}
