package kr.yeollimpyo.importer.sheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class SheetValuesTest {

    @Test
    void blankAndUnknownBecomeNull() {
        assertThat(SheetValues.text(null)).isNull();
        assertThat(SheetValues.text("")).isNull();
        assertThat(SheetValues.text("   ")).isNull();
        assertThat(SheetValues.text("미확인")).isNull();
        assertThat(SheetValues.text(" 미확인 ")).isNull();
    }

    @Test
    void textMentioningUnknownIsKeptAsIs() {
        // "총상금 미확인" 같은 설명은 사실 메모라 지우지 않는다.
        assertThat(SheetValues.text("대상 100만 원 (총상금 미확인)")).isEqualTo("대상 100만 원 (총상금 미확인)");
    }

    @Test
    void parsesDatesTimesAndNumbers() {
        assertThat(SheetValues.date("2026-12-14")).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(SheetValues.date("")).isNull();
        assertThat(SheetValues.time("18:00")).isEqualTo(LocalTime.of(18, 0));
        assertThat(SheetValues.time("18:00 마감")).isEqualTo(LocalTime.of(18, 0));
        assertThat(SheetValues.time("23:59 마감")).isEqualTo(LocalTime.of(23, 59));
        assertThat(SheetValues.time(null)).isNull();
        assertThat(SheetValues.integer("1000")).isEqualTo(1000);
        assertThat(SheetValues.integer("1,000")).isEqualTo(1000);
        assertThat(SheetValues.integer("")).isNull();
        assertThat(SheetValues.flag("O")).isTrue();
        assertThat(SheetValues.flag("")).isFalse();
    }

    @Test
    void malformedValuesFailLoudlyInsteadOfGuessing() {
        assertThatThrownBy(() -> SheetValues.date("12월 14일")).isInstanceOf(SheetFormatException.class);
        assertThatThrownBy(() -> SheetValues.integer("약 100")).isInstanceOf(SheetFormatException.class);
    }
}
