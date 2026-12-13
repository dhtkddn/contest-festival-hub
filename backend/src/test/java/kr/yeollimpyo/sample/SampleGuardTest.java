package kr.yeollimpyo.sample;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import kr.yeollimpyo.common.config.AppEnvironment;
import org.junit.jupiter.api.Test;

class SampleGuardTest {

    @Test
    void refusesInProduction() {
        assertThatThrownBy(() -> SampleGuard.check(AppEnvironment.PROD))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prod");
    }

    @Test
    void allowsLocalAndStaging() {
        assertThatCode(() -> SampleGuard.check(AppEnvironment.LOCAL)).doesNotThrowAnyException();
        assertThatCode(() -> SampleGuard.check(AppEnvironment.STAGING)).doesNotThrowAnyException();
    }
}
