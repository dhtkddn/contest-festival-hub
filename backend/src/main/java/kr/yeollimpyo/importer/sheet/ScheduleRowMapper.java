package kr.yeollimpyo.importer.sheet;

import static kr.yeollimpyo.importer.sheet.SheetValues.date;
import static kr.yeollimpyo.importer.sheet.SheetValues.text;
import static kr.yeollimpyo.importer.sheet.SheetValues.time;

import java.util.Map;
import kr.yeollimpyo.contest.domain.ScheduleKind;
import kr.yeollimpyo.contest.domain.ScheduleMethod;

/** "공모전 일정" 탭 한 행 → ScheduleRow. 종류는 앞 글자로 나누고 원래 이름은 label로 남긴다. */
public class ScheduleRowMapper {

    private static final Map<String, ScheduleMethod> METHOD = Map.of(
            "온라인", ScheduleMethod.ONLINE,
            "오프라인", ScheduleMethod.OFFLINE,
            "우편", ScheduleMethod.POSTAL);

    public ScheduleRow map(Map<String, String> row) {
        String label = text(row.get("일정 종류"));
        String methodText = text(row.get("방식"));
        return new ScheduleRow(
                text(row.get("일정 ID")),
                text(row.get("공모전 ID")),
                kindOf(label),
                label,
                date(row.get("시작일")),
                date(row.get("종료일")),
                time(row.get("시각")),
                methodOf(methodText),
                methodText,
                text(row.get("장소")),
                text(row.get("비고")));
    }

    static ScheduleKind kindOf(String label) {
        if (label == null) return ScheduleKind.ETC;
        if (label.equals("접수")) return ScheduleKind.APPLY;
        if (label.contains("설명회") || label.equals("오리엔테이션")) return ScheduleKind.BRIEFING;
        if (label.startsWith("예선")) return ScheduleKind.PRELIM;
        if (label.startsWith("본선")) return ScheduleKind.FINAL;
        if (label.contains("발표")) return ScheduleKind.ANNOUNCE;
        return ScheduleKind.ETC;
    }

    static ScheduleMethod methodOf(String text) {
        if (text == null) return null;
        if (text.contains("+")) return ScheduleMethod.MIXED;
        return METHOD.get(text);
    }
}
