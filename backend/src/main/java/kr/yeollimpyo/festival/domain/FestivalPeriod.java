package kr.yeollimpyo.festival.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;

/**
 * 축제 기간. 시작일과 종료일을 모두 포함한다. 종료일을 모르면(null) 시작일 하루만 열리는 것으로 센다:
 * 끝난 축제가 "진행 중"으로 남는 것보다 일찍 내려가는 쪽이 덜 해롭다(ADR-0019).
 * 조회 쿼리(FestivalQueryRepository)의 기간 조건과 같은 규칙이어야 한다.
 */
public record FestivalPeriod(LocalDate start, @Nullable LocalDate end) {

    public LocalDate lastDay() {
        return end == null ? start : end;
    }

    public FestivalStatus statusOn(LocalDate today) {
        if (today.isBefore(start)) return FestivalStatus.UPCOMING;
        return today.isAfter(lastDay()) ? FestivalStatus.ENDED : FestivalStatus.ONGOING;
    }

    /** 시작까지 남은 날. 이미 시작했으면 null. */
    public @Nullable Integer daysUntilStart(LocalDate today) {
        return today.isBefore(start) ? (int) ChronoUnit.DAYS.between(today, start) : null;
    }
}
