package kr.yeollimpyo.importer.sheet;

import java.time.LocalDate;
import kr.yeollimpyo.festival.domain.FestivalLinkKind;

public record FestivalRow(
        String name,
        String sidoCode,
        String sigunguCode,
        String sigunguName,
        String place,
        LocalDate startDate,
        LocalDate endDate,
        String note,
        String sourceUrl,
        String linkUrl,
        FestivalLinkKind linkKind,
        String sourceKey) {}
