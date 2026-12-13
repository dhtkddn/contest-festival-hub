package kr.yeollimpyo.contest.application;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import kr.yeollimpyo.contest.domain.ContestLinkKind;
import kr.yeollimpyo.contest.domain.ContestStatus;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.ScheduleKind;
import kr.yeollimpyo.contest.domain.ScheduleMethod;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import org.jspecify.annotations.Nullable;

/**
 * 조회 API 응답. 엔티티를 그대로 내보내지 않는다. 모르는 값은 null(화면이 "주최 측 공지를 확인하세요").
 * 모든 키는 항상 실리고(값이 null이어도), null이 될 수 있는 값만 {@link Nullable}로 표시한다. 명세·웹 타입이 이를 따른다.
 */
public final class ContestViews {

    private ContestViews() {}

    public record CategoryRef(long id, String name, @Nullable String parentName) {}

    /** 목록 카드(CT-06). */
    public record ContestSummary(
            long id,
            String title,
            String hostName,
            ContestStatus status,
            int dDay,
            @Nullable OffsetDateTime applyStart,
            LocalDate applyEndDate,
            @Nullable LocalTime applyEndTime,
            boolean firstCome,
            List<SchoolLevel> targets,
            List<CategoryRef> categories,
            List<ParticipationType> participation,
            List<HostType> hostTypes,
            @Nullable ProgressMode progressMode,
            @Nullable String regionRestrictionText,
            @Nullable Integer ageMin,
            @Nullable Integer ageMax,
            @Nullable String affiliationText,
            @Nullable Long totalPrizeKrw,
            boolean isSample) {}

    /** 공고 달력(CT-13): 그 달에 마감하는 공모전. month는 2027-01 꼴. */
    public record ContestCalendar(String month, List<ContestSummary> items) {}

    public record ContestPage(List<ContestSummary> items, @Nullable String nextCursor, long totalCount) {}

    public record Schedule(
            ScheduleKind kind,
            String label,
            @Nullable LocalDate startDate,
            @Nullable LocalDate endDate,
            @Nullable LocalTime atTime,
            @Nullable ScheduleMethod method,
            @Nullable String methodText,
            @Nullable String place,
            @Nullable String memo) {}

    public record Link(String url, ContestLinkKind kind, boolean primary, @Nullable LocalDate verifiedOn) {}

    /** 상세(CT-07). */
    public record ContestDetail(
            long id,
            String title,
            @Nullable Integer roundNo,
            String hostName,
            @Nullable String organizerName,
            ContestStatus status,
            int dDay,
            @Nullable OffsetDateTime applyStart,
            LocalDate applyEndDate,
            @Nullable LocalTime applyEndTime,
            boolean firstCome,
            List<SchoolLevel> targets,
            List<CategoryRef> categories,
            List<ParticipationType> participation,
            List<HostType> hostTypes,
            @Nullable ProgressMode progressMode,
            @Nullable Integer teamMin,
            @Nullable Integer teamMax,
            @Nullable Integer recruitCount,
            @Nullable Integer ageMin,
            @Nullable Integer ageMax,
            @Nullable String regionRestrictionText,
            boolean affiliationRestricted,
            @Nullable String affiliationText,
            @Nullable String eligibilityRaw,
            @Nullable Long totalPrizeKrw,
            @Nullable String benefits,
            @Nullable String applyMethod,
            @Nullable String entryFee,
            @Nullable String sourceUrl,
            @Nullable LocalDate lastVerifiedOn,
            boolean isSample,
            List<Schedule> schedules,
            List<Link> links) {}

    public record CategoryNode(long id, String name, List<CategoryNode> children) {}
}
