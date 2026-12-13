package kr.yeollimpyo.importer.sheet;

import static kr.yeollimpyo.importer.sheet.SheetValues.date;
import static kr.yeollimpyo.importer.sheet.SheetValues.text;

import java.time.LocalDate;
import java.util.Map;
import kr.yeollimpyo.festival.domain.FestivalLinkKind;

/** "축제 목록"(예전 구조) 탭 한 행 → FestivalRow. "상태" 칸은 날짜로 계산하므로 버린다(ADR-0002). */
public class FestivalRowMapper {

    private final RegionMatcher regions;

    public FestivalRowMapper(RegionMatcher regions) {
        this.regions = regions;
    }

    public FestivalRow map(Map<String, String> row) {
        String name = text(row.get("축제명"));
        String sidoText = text(row.get("시도"));
        String sidoCode = regions.sido(sidoText)
                .orElseThrow(() -> new SheetFormatException("축제 '" + name + "'의 시도 '" + sidoText + "'를 찾지 못했습니다"));
        String sigunguName = text(row.get("시군구"));
        LocalDate start = date(row.get("시작일"));
        return new FestivalRow(
                name,
                sidoCode,
                regions.sigungu(sidoCode, sigunguName).orElse(null),
                sigunguName,
                text(row.get("장소")),
                start,
                date(row.get("종료일")),
                text(row.get("비고")),
                text(row.get("출처")),
                text(row.get("축제 페이지")),
                linkKindOf(text(row.get("링크 종류"))),
                name + "|" + start);
    }

    static FestivalLinkKind linkKindOf(String text) {
        if (text == null) return FestivalLinkKind.AGGREGATOR;
        if (text.contains("공식")) return FestivalLinkKind.OFFICIAL;
        if (text.contains("문체부")) return FestivalLinkKind.GOV_LIST;
        if (text.contains("관광공사")) return FestivalLinkKind.TOURISM_ORG;
        return FestivalLinkKind.AGGREGATOR;
    }
}
