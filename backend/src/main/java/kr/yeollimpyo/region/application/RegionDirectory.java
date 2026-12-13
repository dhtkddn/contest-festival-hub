package kr.yeollimpyo.region.application;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 시도·시군구 코드와 이름(ADR-0009). 지역 표는 마이그레이션으로만 바뀐다. */
@Service
@Transactional(readOnly = true)
public class RegionDirectory {

    public record Sigungu(String code, String name) {}

    public record Sido(String code, String name, @Nullable String shortName, List<Sigungu> sigungu) {}

    private final JdbcClient jdbc;

    public RegionDirectory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 시도(코드순)와 그 아래 시군구(코드순). */
    public List<Sido> tree() {
        Map<String, Sido> byCode = new LinkedHashMap<>();
        jdbc.sql("SELECT code, parent_code, name, short_name FROM region ORDER BY (parent_code IS NOT NULL), code")
                .query((rs, i) -> {
                    String parent = rs.getString("parent_code");
                    if (parent == null) {
                        byCode.put(rs.getString("code"), new Sido(rs.getString("code"), rs.getString("name"),
                                rs.getString("short_name"), new ArrayList<>()));
                    } else {
                        byCode.get(parent).sigungu().add(new Sigungu(rs.getString("code"), rs.getString("name")));
                    }
                    return 0;
                })
                .list();
        return List.copyOf(byCode.values());
    }

    public boolean isSido(String code) {
        return exists("SELECT COUNT(*) FROM region WHERE code = ? AND level = 'SIDO'", code);
    }

    public boolean isSigunguOf(String sigungu, String sido) {
        return exists("SELECT COUNT(*) FROM region WHERE code = ? AND parent_code = ?", sigungu, sido);
    }

    private boolean exists(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Long.class).single() > 0;
    }
}
