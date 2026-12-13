package kr.yeollimpyo.festival.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FestivalPeriodTest {

    static final LocalDate TODAY = LocalDate.parse("2026-12-13");

    static FestivalPeriod period(String start, String end) {
        return new FestivalPeriod(LocalDate.parse(start), end == null ? null : LocalDate.parse(end));
    }

    @Test
    void statusFollowsDates() {
        assertThat(period("2026-12-14", "2026-12-20").statusOn(TODAY)).isEqualTo(FestivalStatus.UPCOMING);
        assertThat(period("2026-12-13", "2026-12-20").statusOn(TODAY)).isEqualTo(FestivalStatus.ONGOING);
        assertThat(period("2026-12-01", "2026-12-13").statusOn(TODAY)).isEqualTo(FestivalStatus.ONGOING);
        assertThat(period("2026-12-01", "2026-12-12").statusOn(TODAY)).isEqualTo(FestivalStatus.ENDED);
    }

    @Test
    void unknownEndDateCountsAsStartDayOnly() {
        assertThat(period("2026-12-13", null).statusOn(TODAY)).isEqualTo(FestivalStatus.ONGOING);
        assertThat(period("2026-12-12", null).statusOn(TODAY)).isEqualTo(FestivalStatus.ENDED);
    }

    @Test
    void daysUntilStartOnlyForUpcoming() {
        assertThat(period("2026-12-20", "2026-12-25").daysUntilStart(TODAY)).isEqualTo(7);
        assertThat(period("2026-12-13", "2026-12-25").daysUntilStart(TODAY)).isNull();
        assertThat(period("2026-12-01", "2026-12-02").daysUntilStart(TODAY)).isNull();
    }
}
