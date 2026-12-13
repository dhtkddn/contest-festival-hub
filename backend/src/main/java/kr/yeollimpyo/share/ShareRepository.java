package kr.yeollimpyo.share;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ShareRepository {

    /** sitemap 한 파일에 넣을 수 있는 주소는 5만 개. 넉넉히 아래에서 자른다. */
    static final int LIMIT = 20_000;

    public record Entry(long id, LocalDate lastModified) {}

    private final JdbcClient jdbc;

    public ShareRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 보이는 것만, 견본은 뺀다. */
    public List<Entry> contests() {
        return entries("contest");
    }

    public List<Entry> festivals() {
        return entries("festival");
    }

    private List<Entry> entries(String table) {
        return jdbc.sql("SELECT id, DATE(updated_at) AS modified FROM " + table
                        + " WHERE hidden_at IS NULL AND is_sample = FALSE ORDER BY id DESC LIMIT " + LIMIT)
                .query((rs, i) -> new Entry(rs.getLong("id"), rs.getObject("modified", LocalDate.class)))
                .list();
    }
}
