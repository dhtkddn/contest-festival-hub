package kr.yeollimpyo.importer.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RegionMatcherTest {

    static final List<RegionRef> REGIONS = List.of(
            new RegionRef("11", null, "서울특별시", "서울", null),
            new RegionRef("26", null, "부산광역시", "부산", null),
            new RegionRef("48", null, "경상남도", "경남", null),
            new RegionRef("43", null, "충청북도", "충북", null),
            new RegionRef("51", null, "강원특별자치도", "강원", "강원도"),
            new RegionRef("11680", "11", "강남구", null, null));

    final RegionMatcher matcher = new RegionMatcher(REGIONS);

    @Test
    void findsSidoByShortFullOrFormerName() {
        assertThat(matcher.sido("서울")).hasValue("11");
        assertThat(matcher.sido("부산광역시")).hasValue("26");
        assertThat(matcher.sido("강원도")).hasValue("51");
        assertThat(matcher.sido("없는도")).isEmpty();
    }

    @Test
    void findsSigunguWithinSido() {
        assertThat(matcher.sigungu("11", "강남구")).hasValue("11680");
        assertThat(matcher.sigungu("26", "강남구")).isEmpty();
    }

    @Test
    void splitsMultiRegionRestriction() {
        RegionMatch match = matcher.restriction("부산·경남");

        assertThat(match.codes()).containsExactly("26", "48");
        assertThat(match.warnings()).isEmpty();
    }

    @Test
    void unknownSigunguFallsBackToSidoWithWarning() {
        // 시군구 목록은 4단계에 들어온다. 그때까지는 시도 단위로 (넓게) 제한하고 경고를 남긴다.
        RegionMatch match = matcher.restriction("충북 충주");

        assertThat(match.codes()).containsExactly("43");
        assertThat(match.warnings()).singleElement().asString().contains("충주");
    }

    @Test
    void unknownRegionIsReportedNotGuessed() {
        RegionMatch match = matcher.restriction("해외");

        assertThat(match.codes()).isEmpty();
        assertThat(match.warnings()).singleElement().asString().contains("해외");
    }
}
