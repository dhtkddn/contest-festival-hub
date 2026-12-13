package kr.yeollimpyo.importer.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import kr.yeollimpyo.festival.domain.FestivalLinkKind;
import org.junit.jupiter.api.Test;

class FestivalRowMapperTest {

    final FestivalRowMapper mapper = new FestivalRowMapper(new RegionMatcher(RegionMatcherTest.REGIONS));

    static Map<String, String> row(Map<String, String> overrides) {
        Map<String, String> r = new HashMap<>();
        r.put("축제명", "강남아이즈 미디어 윈터페스타");
        r.put("상태 (12/13 기준)", "진행 중");
        r.put("시도", "서울");
        r.put("시군구", "강남구");
        r.put("장소", "삼성역 일대");
        r.put("시작일", "2026-12-03");
        r.put("종료일", "2026-12-27");
        r.put("비고", "미디어아트, 문화공연");
        r.put("출처", "https://www.mcst.go.kr/site/s_culture/festival/festivalList.jsp");
        r.put("축제 페이지", "https://www.mcst.go.kr/site/s_culture/festival/festivalList.jsp");
        r.put("링크 종류", "문체부 축제 목록");
        r.putAll(overrides);
        return r;
    }

    @Test
    void mapsRegionDatesAndLink() {
        FestivalRow f = mapper.map(row(Map.of()));

        assertThat(f.sidoCode()).isEqualTo("11");
        assertThat(f.sigunguCode()).isEqualTo("11680");
        assertThat(f.sigunguName()).isEqualTo("강남구");
        assertThat(f.startDate()).isEqualTo(LocalDate.of(2026, 12, 3));
        assertThat(f.endDate()).isEqualTo(LocalDate.of(2026, 12, 27));
        assertThat(f.note()).isEqualTo("미디어아트, 문화공연");
        assertThat(f.linkKind()).isEqualTo(FestivalLinkKind.GOV_LIST);
        assertThat(f.sourceKey()).isEqualTo("강남아이즈 미디어 윈터페스타|2026-12-03");
    }

    @Test
    void unknownSigunguKeepsNameWithoutCode() {
        FestivalRow f = mapper.map(row(Map.of("시군구", "중구")));

        assertThat(f.sigunguCode()).isNull();
        assertThat(f.sigunguName()).isEqualTo("중구");
    }

    @Test
    void missingEndDateAndSigunguAreNull() {
        FestivalRow f = mapper.map(row(Map.of("종료일", "", "시군구", "")));

        assertThat(f.endDate()).isNull();
        assertThat(f.sigunguName()).isNull();
    }

    @Test
    void cityOfficialPagesAreOfficialLinks() {
        assertThat(mapper.map(row(Map.of("링크 종류", "서울시 공식 안내"))).linkKind()).isEqualTo(FestivalLinkKind.OFFICIAL);
        assertThat(mapper.map(row(Map.of("링크 종류", "한국관광공사"))).linkKind()).isEqualTo(FestivalLinkKind.TOURISM_ORG);
        assertThat(mapper.map(row(Map.of("링크 종류", "모음 글"))).linkKind()).isEqualTo(FestivalLinkKind.AGGREGATOR);
    }
}
