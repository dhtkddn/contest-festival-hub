package kr.yeollimpyo.sample;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import kr.yeollimpyo.importer.sheet.ContestRow;
import org.junit.jupiter.api.Test;

class SampleContestGeneratorTest {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-13T00:00:00Z"), ZoneId.of("Asia/Seoul"));
    static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    static final List<String> CATEGORIES = List.of("AI·머신러닝", "해커톤", "시·소설·동화", "포스터·일러스트", "작곡·음원");
    static final List<String> SIDO = List.of("11", "26", "48", "50");

    final SampleContestGenerator generator = new SampleContestGenerator(CLOCK, CATEGORIES, SIDO);

    @Test
    void generatesRequestedCountClearlyMarkedAsSamples() {
        List<ContestRow> rows = generator.generate(200, 42L);

        assertThat(rows).hasSize(200);
        assertThat(rows).allSatisfy(r -> {
            assertThat(r.title()).startsWith("[견본] ");
            assertThat(r.hostName()).startsWith("[견본] ");
            assertThat(r.sheetId()).startsWith("S");
        });
        assertThat(rows.stream().map(ContestRow::sheetId).distinct()).hasSize(200);
    }

    @Test
    void sameSeedGivesSameData() {
        assertThat(generator.generate(50, 7L)).isEqualTo(generator.generate(50, 7L));
        assertThat(generator.generate(50, 7L)).isNotEqualTo(generator.generate(50, 8L));
    }

    @Test
    void deadlinesSpreadAroundTodayIncludingSomePast() {
        List<ContestRow> rows = generator.generate(200, 42L);

        assertThat(rows).allSatisfy(r -> assertThat(r.applyEndDate())
                .isBetween(TODAY.minusDays(30), TODAY.plusDays(90)));
        assertThat(rows).anySatisfy(r -> assertThat(r.applyEndDate()).isBefore(TODAY)); // 지난 공모전 화면용
        assertThat(rows).anySatisfy(r -> assertThat(r.applyEndDate()).isEqualTo(TODAY)); // "오늘 마감"
        assertThat(rows).anySatisfy(r -> assertThat(r.applyStart()).isAfter(TODAY)); // 접수 예정
    }

    @Test
    void coversEveryFilterValue() {
        List<ContestRow> rows = generator.generate(200, 42L);

        Set<SchoolLevel> levels = rows.stream().flatMap(r -> r.targets().stream()).collect(Collectors.toSet());
        assertThat(levels).isEqualTo(EnumSet.allOf(SchoolLevel.class));
        assertThat(rows.stream().flatMap(r -> r.categoryNames().stream()).distinct()).hasSameSizeAs(CATEGORIES);
        assertThat(rows).anySatisfy(r -> assertThat(r.regionCodes()).isNotEmpty());
        assertThat(rows).anySatisfy(r -> assertThat(r.regionCodes()).isEmpty());
        assertThat(rows).anySatisfy(r -> assertThat(r.totalPrizeKrw()).isNull());
        assertThat(rows).anySatisfy(r -> assertThat(r.ageMin()).isNotNull());
        assertThat(rows).allSatisfy(r -> assertThat(r.targets()).isNotEmpty());
    }

    @Test
    void validRanges() {
        assertThat(generator.generate(200, 42L)).allSatisfy(r -> {
            if (r.teamMin() != null && r.teamMax() != null) assertThat(r.teamMin()).isLessThanOrEqualTo(r.teamMax());
            if (r.ageMin() != null && r.ageMax() != null) assertThat(r.ageMin()).isLessThanOrEqualTo(r.ageMax());
            if (r.applyStart() != null) assertThat(r.applyStart()).isBeforeOrEqualTo(r.applyEndDate());
        });
    }
}
