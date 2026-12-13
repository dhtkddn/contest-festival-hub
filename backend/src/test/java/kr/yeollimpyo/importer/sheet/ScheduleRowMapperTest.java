package kr.yeollimpyo.importer.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;
import kr.yeollimpyo.contest.domain.ScheduleKind;
import kr.yeollimpyo.contest.domain.ScheduleMethod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScheduleRowMapperTest {

    final ScheduleRowMapper mapper = new ScheduleRowMapper();

    static Map<String, String> row(String kind, String method, String time) {
        Map<String, String> r = new HashMap<>();
        r.put("일정 ID", "S0005");
        r.put("공모전 ID", "K0002");
        r.put("일정 종류", kind);
        r.put("시작일", "2027-01-07");
        r.put("종료일", "2027-01-09");
        r.put("시각", time);
        r.put("방식", method);
        r.put("장소", "국립한국교통대 충주캠퍼스");
        r.put("비고", "");
        return r;
    }

    @ParameterizedTest
    @CsvSource({
        "접수, APPLY",
        "사전 설명회, BRIEFING",
        "오리엔테이션, BRIEFING",
        "예선 1차, PRELIM",
        "본선 (해커톤), FINAL",
        "본선, FINAL",
        "결과 발표, ANNOUNCE",
        "사전 캠프, ETC",
        "후속 행사, ETC"
    })
    void mapsKindAndKeepsOriginalLabel(String label, ScheduleKind kind) {
        ScheduleRow s = mapper.map(row(label, "", ""));

        assertThat(s.kind()).isEqualTo(kind);
        assertThat(s.label()).isEqualTo(label);
    }

    @ParameterizedTest
    @CsvSource({"온라인, ONLINE", "오프라인, OFFLINE", "우편, POSTAL", "우편 + 이메일, MIXED"})
    void mapsMethodAndKeepsOriginalText(String text, ScheduleMethod method) {
        ScheduleRow s = mapper.map(row("본선", text, ""));

        assertThat(s.method()).isEqualTo(method);
        assertThat(s.methodText()).isEqualTo(text);
    }

    @Test
    void mapsDatesTimeAndPlace() {
        ScheduleRow s = mapper.map(row("접수", "", "18:00 마감"));

        assertThat(s.contestSheetId()).isEqualTo("K0002");
        assertThat(s.startDate()).isEqualTo(LocalDate.of(2027, 1, 7));
        assertThat(s.endDate()).isEqualTo(LocalDate.of(2027, 1, 9));
        assertThat(s.atTime()).isEqualTo(LocalTime.of(18, 0));
        assertThat(s.method()).isNull();
        assertThat(s.place()).isEqualTo("국립한국교통대 충주캠퍼스");
    }
}
