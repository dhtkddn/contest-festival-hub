package kr.yeollimpyo.importer.publicdata;

import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import kr.yeollimpyo.importer.sheet.RegionMatcher;
import kr.yeollimpyo.importer.sheet.RegionRef;
import kr.yeollimpyo.importer.sheet.SheetFormatException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공공데이터포털 "전국문화축제표준데이터" CSV 파일을 festival 표에 넣는다(브리프 5.3절).
 * 사람이 내려받은 파일을 읽을 뿐 사이트를 자동으로 긁지 않는다.
 * 같은 축제(이름, 시작일, 주소가 같음)는 새로 넣지 않고 값을 갱신한다. 관리자가 숨긴 축제는 숨긴 채로 둔다.
 */
@Component
public class PublicFestivalImporter {

    static final String SOURCE = "PUBLIC_DATA";
    static final String IMPORTED_BY = "import:public-data";
    private static final Charset EUC_KR = Charset.forName("MS949");

    private final JdbcClient jdbc;

    public PublicFestivalImporter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public PublicFestivalReport importFile(Path file) {
        List<Map<String, String>> rows = read(file);
        PublicFestivalRowMapper mapper = new PublicFestivalRowMapper(new RegionMatcher(loadRegions()));
        List<String> warnings = new ArrayList<>();
        int inserted = 0;
        int updated = 0;
        int skipped = 0;
        for (Map<String, String> raw : rows) {
            PublicFestivalRowMapper.Result result = mapper.map(raw);
            if (result.row() == null) {
                skipped++;
                warnings.add(result.problem());
                continue;
            }
            if (result.warning() != null) warnings.add(result.warning());
            if (upsert(result.row())) inserted++;
            else updated++;
        }
        return new PublicFestivalReport(inserted, updated, skipped, warnings);
    }

    /** @return 새로 넣었으면 true, 있던 행을 갱신했으면 false */
    private boolean upsert(PublicFestivalRow f) {
        Optional<Long> existing = jdbc.sql("SELECT id FROM festival WHERE source = ? AND source_key = ?")
                .params(SOURCE, f.sourceKey()).query(Long.class).optional();
        long id;
        if (existing.isPresent()) {
            id = existing.get();
            jdbc.sql("""
                    UPDATE festival SET sido_code = ?, sigungu_code = ?, sigungu_name = ?, place = ?,
                        road_address = ?, jibun_address = ?, latitude = ?, longitude = ?, end_date = ?,
                        contact = ?, organizer = ?, last_verified_on = ?, updated_by = ?
                    WHERE id = ?""")
                    .params(f.sidoCode(), f.sigunguCode(), f.sigunguName(), f.place(), f.roadAddress(),
                            f.jibunAddress(), f.latitude(), f.longitude(), f.endDate(), f.contact(), f.organizer(),
                            f.dataDate(), IMPORTED_BY, id)
                    .update();
            jdbc.sql("DELETE FROM festival_link WHERE festival_id = ?").param(id).update();
        } else {
            GeneratedKeyHolder keys = new GeneratedKeyHolder();
            jdbc.sql("""
                    INSERT INTO festival (name, sido_code, sigungu_code, sigungu_name, place, road_address,
                        jibun_address, latitude, longitude, start_date, end_date, contact, organizer,
                        source, source_key, last_verified_on, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                    .params(f.name(), f.sidoCode(), f.sigunguCode(), f.sigunguName(), f.place(), f.roadAddress(),
                            f.jibunAddress(), f.latitude(), f.longitude(), f.startDate(), f.endDate(), f.contact(),
                            f.organizer(), SOURCE, f.sourceKey(), f.dataDate(), IMPORTED_BY, IMPORTED_BY)
                    .update(keys);
            id = keys.getKey().longValue();
        }
        if (f.homepage() != null) {
            jdbc.sql("INSERT INTO festival_link (festival_id, url, kind, is_primary) VALUES (?, ?, 'OFFICIAL', TRUE)")
                    .params(id, f.homepage()).update();
        }
        return existing.isEmpty();
    }

    private List<RegionRef> loadRegions() {
        return jdbc.sql("SELECT code, parent_code, name, short_name, former_names FROM region")
                .query((rs, n) -> new RegionRef(rs.getString("code"), rs.getString("parent_code"), rs.getString("name"),
                        rs.getString("short_name"), rs.getString("former_names")))
                .list();
    }

    /** UTF-8로 읽히면 UTF-8, 아니면 포털 파일에 흔한 EUC-KR(MS949)로 읽는다. */
    static List<Map<String, String>> read(Path file) {
        String content;
        try {
            byte[] bytes = Files.readAllBytes(file);
            try {
                content = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException notUtf8) {
                content = new String(bytes, EUC_KR);
            }
        } catch (IOException e) {
            throw new IllegalStateException("파일을 읽지 못했습니다: " + file.toAbsolutePath(), e);
        }
        if (content.startsWith("﻿")) content = content.substring(1);

        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true).get();
        try (CSVParser parser = format.parse(new StringReader(content))) {
            List<String> missing = PublicFestivalRowMapper.REQUIRED_COLUMNS.stream()
                    .filter(c -> !parser.getHeaderMap().containsKey(c)).toList();
            if (!missing.isEmpty()) {
                throw new SheetFormatException("전국문화축제표준데이터 파일이 아닙니다. 없는 열: " + String.join(", ", missing));
            }
            List<Map<String, String>> rows = new ArrayList<>();
            for (CSVRecord record : parser) rows.add(new LinkedHashMap<>(record.toMap()));
            return rows;
        } catch (IOException e) {
            throw new IllegalStateException("CSV를 읽지 못했습니다: " + file.toAbsolutePath(), e);
        }
    }
}
