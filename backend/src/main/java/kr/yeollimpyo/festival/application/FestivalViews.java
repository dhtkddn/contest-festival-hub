package kr.yeollimpyo.festival.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import kr.yeollimpyo.festival.domain.FestivalLinkKind;
import kr.yeollimpyo.festival.domain.FestivalStatus;
import org.jspecify.annotations.Nullable;

/** 축제 조회 API 응답. 모르는 값은 null로 싣는다(화면이 "주최 측 공지를 확인하세요"). */
public final class FestivalViews {

    private FestivalViews() {}

    public enum RegionLevel { SIDO, SIGUNGU }

    /**
     * 지도 한 조각의 축제 수.
     *
     * @param name 시도는 줄임 이름(서울, 충남), 시군구는 공식 이름
     */
    public record RegionCount(String code, String name, long count) {}

    /**
     * 지역별 축제 수(FE-01~04).
     *
     * @param to null이면 from 이후 전부(진행 중 + 예정)
     * @param sido 시군구별로 볼 때의 시도 코드
     * @param unknownCount 시군구별로 볼 때, 시군구를 모르는 축제 수. total에는 들어간다
     */
    public record RegionCounts(LocalDate from, @Nullable LocalDate to, RegionLevel level, @Nullable String sido,
                               long total, long unknownCount, List<RegionCount> regions) {}

    public record FestivalSummary(
            long id,
            String name,
            String sidoCode,
            String sidoName,
            @Nullable String sigunguCode,
            @Nullable String sigunguName,
            @Nullable String place,
            LocalDate startDate,
            @Nullable LocalDate endDate,
            FestivalStatus status,
            @Nullable Integer daysUntilStart,
            boolean isSample) {}

    public record FestivalPage(List<FestivalSummary> items, @Nullable String nextCursor, long totalCount) {}

    /** 내 주변(FE-06). 좌표가 있는 축제만 나온다. */
    public record NearbyFestival(
            long id,
            String name,
            String sidoCode,
            String sidoName,
            @Nullable String sigunguCode,
            @Nullable String sigunguName,
            @Nullable String place,
            LocalDate startDate,
            @Nullable LocalDate endDate,
            FestivalStatus status,
            @Nullable Integer daysUntilStart,
            boolean isSample,
            BigDecimal latitude,
            BigDecimal longitude,
            double distanceKm) {}

    public record NearbyFestivals(List<NearbyFestival> items) {}

    public record FestivalLink(String url, FestivalLinkKind kind, boolean primary, @Nullable LocalDate verifiedOn) {}

    public record FestivalDetail(
            long id,
            String name,
            String sidoCode,
            String sidoName,
            @Nullable String sigunguCode,
            @Nullable String sigunguName,
            @Nullable String place,
            @Nullable String roadAddress,
            @Nullable String jibunAddress,
            @Nullable BigDecimal latitude,
            @Nullable BigDecimal longitude,
            LocalDate startDate,
            @Nullable LocalDate endDate,
            FestivalStatus status,
            @Nullable Integer daysUntilStart,
            @Nullable String openingHours,
            @Nullable String fee,
            @Nullable String contact,
            @Nullable String organizer,
            @Nullable String note,
            String source,
            @Nullable String sourceUrl,
            @Nullable LocalDate lastVerifiedOn,
            boolean isSample,
            List<FestivalLink> links) {}
}
