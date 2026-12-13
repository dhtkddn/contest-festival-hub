package kr.yeollimpyo.contest.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import kr.yeollimpyo.common.time.TimeConfig;

/**
 * 접수 기간과 그 계산 규칙의 유일한 자리(ADR-0002). 경계 사례는 shared/contest-period-cases.json.
 *
 * <ul>
 *   <li>시작 시각이 없으면 등록 때부터 접수 중으로 본다.</li>
 *   <li>마감 시각이 없으면 마감일 23:59까지(다음 날 00:00에 마감). 마감 시각이 있으면 그 시각에 마감.</li>
 *   <li>D-day는 한국 날짜 기준 "마감일 - 오늘". 0이면 "오늘 마감".</li>
 * </ul>
 */
public record ContestPeriod(LocalDateTime applyStart, LocalDate applyEndDate, LocalTime applyEndTime) {

    public ContestPeriod {
        if (applyEndDate == null) throw new IllegalArgumentException("마감일은 필수입니다");
    }

    public ContestStatus statusAt(Instant now) {
        if (!now.isBefore(deadline())) return ContestStatus.CLOSED;
        if (applyStart != null && now.isBefore(applyStart.atZone(TimeConfig.SEOUL).toInstant())) {
            return ContestStatus.UPCOMING;
        }
        return ContestStatus.OPEN;
    }

    public int dDayAt(Instant now) {
        LocalDate today = now.atZone(TimeConfig.SEOUL).toLocalDate();
        return (int) ChronoUnit.DAYS.between(today, applyEndDate);
    }

    /** 이 시각부터 마감(이 시각은 포함하지 않는다). */
    public Instant deadline() {
        return closesAt().atZone(TimeConfig.SEOUL).toInstant();
    }

    /** deadline()의 한국 시각. DB의 apply_closes_at 열(V9)과 같은 값이어야 한다(ContestQueryIT). */
    public LocalDateTime closesAt() {
        return applyEndTime == null ? applyEndDate.plusDays(1).atStartOfDay() : applyEndDate.atTime(applyEndTime);
    }
}
