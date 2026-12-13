package kr.yeollimpyo.importer.publicdata;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 전국문화축제표준데이터 한 행을 festival 표에 맞춘 것. */
public record PublicFestivalRow(
        String name,
        String sidoCode,
        @Nullable String sigunguCode,
        @Nullable String sigunguName,
        @Nullable String place,
        @Nullable String roadAddress,
        @Nullable String jibunAddress,
        @Nullable BigDecimal latitude,
        @Nullable BigDecimal longitude,
        LocalDate startDate,
        @Nullable LocalDate endDate,
        @Nullable String contact,
        @Nullable String organizer,
        @Nullable String homepage,
        @Nullable LocalDate dataDate,
        String sourceKey) {}
