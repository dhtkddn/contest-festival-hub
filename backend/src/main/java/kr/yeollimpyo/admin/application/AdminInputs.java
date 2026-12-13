package kr.yeollimpyo.admin.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import kr.yeollimpyo.contest.domain.ContestLinkKind;
import kr.yeollimpyo.contest.domain.HostType;
import kr.yeollimpyo.contest.domain.ParticipationType;
import kr.yeollimpyo.contest.domain.ProgressMode;
import kr.yeollimpyo.contest.domain.ScheduleKind;
import kr.yeollimpyo.contest.domain.ScheduleMethod;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import kr.yeollimpyo.festival.domain.FestivalLinkKind;
import org.jspecify.annotations.Nullable;

/** 관리자가 등록·수정할 때 보내는 값. 모르는 값은 비워 둔다(null). 수정은 보낸 값으로 전부 바꾼다. */
public final class AdminInputs {

    private AdminInputs() {}

    public record ContestLinkInput(@NotBlank @Size(max = 1000) String url, @NotNull ContestLinkKind kind, boolean primary) {}

    public record ScheduleInput(@NotNull ScheduleKind kind, @NotBlank @Size(max = 100) String label,
                                @Nullable LocalDate startDate, @Nullable LocalDate endDate, @Nullable LocalTime atTime,
                                @Nullable ScheduleMethod method, @Nullable @Size(max = 100) String methodText,
                                @Nullable @Size(max = 200) String place, @Nullable @Size(max = 300) String memo) {}

    public record ContestInput(
            @NotBlank(message = "공모전 이름을 적어 주세요.") @Size(max = 200) String title,
            @NotBlank(message = "주최를 적어 주세요.") @Size(max = 300) String hostName,
            @Nullable @Size(max = 300) String organizerName,
            @Nullable LocalDate applyStart,
            @NotNull(message = "접수 마감일을 적어 주세요.") LocalDate applyEndDate,
            @Nullable LocalTime applyEndTime,
            boolean firstCome,
            @NotNull @Size(max = 10) List<Long> categoryIds,
            @NotNull Set<SchoolLevel> targets,
            @NotNull Set<ParticipationType> participation,
            @NotNull Set<HostType> hostTypes,
            @Nullable ProgressMode progressMode,
            @Nullable @Min(1) Integer teamMin,
            @Nullable @Min(1) Integer teamMax,
            @Nullable @Min(1) Integer recruitCount,
            @Nullable @Min(0) @Max(150) Integer ageMin,
            @Nullable @Min(0) @Max(150) Integer ageMax,
            @Nullable @Size(max = 200) String regionRestrictionText,
            @NotNull @Size(max = 50) List<String> regionCodes,
            boolean affiliationRestricted,
            @Nullable @Size(max = 300) String affiliationText,
            @Nullable @Size(max = 5000) String eligibilityRaw,
            @Nullable @PositiveOrZero Long totalPrizeKrw,
            @Nullable @Size(max = 300) String benefits,
            @Nullable @Size(max = 200) String applyMethod,
            @Nullable @Size(max = 200) String entryFee,
            @Nullable @Size(max = 500) String internalNote,
            @Nullable @Size(max = 1000) String sourceUrl,
            @Nullable LocalDate lastVerifiedOn,
            @NotNull @Size(max = 10) List<@Valid @NotNull ContestLinkInput> links,
            @NotNull @Size(max = 30) List<@Valid @NotNull ScheduleInput> schedules) {}

    public record FestivalLinkInput(@NotBlank @Size(max = 1000) String url, @NotNull FestivalLinkKind kind, boolean primary) {}

    public record FestivalInput(
            @NotBlank(message = "축제 이름을 적어 주세요.") @Size(max = 200) String name,
            @NotBlank(message = "시도를 골라 주세요.") @Size(max = 10) String sidoCode,
            @Nullable @Size(max = 10) String sigunguCode,
            @Nullable @Size(max = 300) String place,
            @Nullable @Size(max = 300) String roadAddress,
            @Nullable @Size(max = 300) String jibunAddress,
            @Nullable BigDecimal latitude,
            @Nullable BigDecimal longitude,
            @NotNull(message = "시작일을 적어 주세요.") LocalDate startDate,
            @Nullable LocalDate endDate,
            @Nullable @Size(max = 200) String openingHours,
            @Nullable @Size(max = 200) String fee,
            @Nullable @Size(max = 100) String contact,
            @Nullable @Size(max = 300) String organizer,
            @Nullable @Size(max = 500) String note,
            @Nullable @Size(max = 1000) String sourceUrl,
            @Nullable LocalDate lastVerifiedOn,
            @NotNull @Size(max = 10) List<@Valid @NotNull FestivalLinkInput> links) {}
}
