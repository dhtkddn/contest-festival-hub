package kr.yeollimpyo.contest.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 웹(contestPeriod.test.ts)과 같은 경계 사례 표로 검증한다(ADR-0002). */
class ContestPeriodTest {

    record Case(String name, OffsetDateTime now, LocalDate applyStart, LocalDate applyEndDate, LocalTime applyEndTime,
            ContestStatus status, int dDay) {
        @Override
        public String toString() {
            return name;
        }
    }

    static Stream<Case> cases() {
        JsonNode root = JsonMapper.builder().build().readTree(Path.of("../shared/contest-period-cases.json").toFile());
        List<Case> list = root.get("cases").valueStream().map(n -> new Case(
                n.get("name").asString(),
                OffsetDateTime.parse(n.get("now").asString()),
                n.get("applyStart").isNull() ? null : LocalDate.parse(n.get("applyStart").asString()),
                LocalDate.parse(n.get("applyEndDate").asString()),
                n.get("applyEndTime").isNull() ? null : LocalTime.parse(n.get("applyEndTime").asString()),
                ContestStatus.valueOf(n.get("status").asString()),
                n.get("dDay").asInt())).toList();
        return list.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void statusAndDDayFollowTheSharedTable(Case c) {
        ContestPeriod period = new ContestPeriod(
                c.applyStart() == null ? null : c.applyStart().atStartOfDay(), c.applyEndDate(), c.applyEndTime());

        assertThat(period.statusAt(c.now().toInstant())).isEqualTo(c.status());
        assertThat(period.dDayAt(c.now().toInstant())).isEqualTo(c.dDay());
    }
}
