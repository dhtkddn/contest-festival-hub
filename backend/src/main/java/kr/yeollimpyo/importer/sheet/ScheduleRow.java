package kr.yeollimpyo.importer.sheet;

import java.time.LocalDate;
import java.time.LocalTime;
import kr.yeollimpyo.contest.domain.ScheduleKind;
import kr.yeollimpyo.contest.domain.ScheduleMethod;

public record ScheduleRow(
        String sheetId,
        String contestSheetId,
        ScheduleKind kind,
        String label,
        LocalDate startDate,
        LocalDate endDate,
        LocalTime atTime,
        ScheduleMethod method,
        String methodText,
        String place,
        String memo) {}
