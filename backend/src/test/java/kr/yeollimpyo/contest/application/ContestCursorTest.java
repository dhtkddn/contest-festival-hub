package kr.yeollimpyo.contest.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import kr.yeollimpyo.common.error.BadRequestException;
import org.junit.jupiter.api.Test;

class ContestCursorTest {

    @Test
    void roundTripsEverySort() {
        var deadline = ContestCursor.deadline(LocalDate.of(2026, 12, 20), null, 7);
        var latest = ContestCursor.latest(LocalDateTime.of(2026, 12, 1, 10, 0, 0, 123_456_000), 8);
        var prizeKnown = ContestCursor.prize(1_000_000L, 9);
        var prizeUnknown = ContestCursor.prize(null, 10);

        assertThat(ContestCursor.decode(deadline.encode(), ContestSort.DEADLINE)).isEqualTo(deadline);
        assertThat(ContestCursor.decode(latest.encode(), ContestSort.LATEST)).isEqualTo(latest);
        assertThat(ContestCursor.decode(prizeKnown.encode(), ContestSort.PRIZE)).isEqualTo(prizeKnown);
        assertThat(ContestCursor.decode(prizeUnknown.encode(), ContestSort.PRIZE)).isEqualTo(prizeUnknown);
    }

    @Test
    void missingEndTimeSortsAsEndOfDay() {
        assertThat(ContestCursor.deadline(LocalDate.of(2026, 12, 20), null, 1).endTime())
                .isEqualTo(LocalTime.of(23, 59, 59));
    }

    @Test
    void emptyCursorMeansFirstPage() {
        assertThat(ContestCursor.decode(null, ContestSort.DEADLINE)).isNull();
        assertThat(ContestCursor.decode(" ", ContestSort.DEADLINE)).isNull();
    }

    @Test
    void rejectsGarbageAndOtherSorts() {
        String latest = ContestCursor.latest(LocalDateTime.of(2026, 12, 1, 10, 0), 1).encode();

        assertThatThrownBy(() -> ContestCursor.decode("!!!", ContestSort.DEADLINE)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ContestCursor.decode("REVBRExJTkV8eA", ContestSort.DEADLINE)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ContestCursor.decode(latest, ContestSort.PRIZE)).isInstanceOf(BadRequestException.class);
    }
}
