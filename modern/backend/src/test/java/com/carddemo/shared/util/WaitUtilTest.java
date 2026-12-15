package com.carddemo.shared.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class WaitUtilTest {

    @Test
    void convertsCentisecondsToMillisAndInvokesSleeper() {
        AtomicLong slept = new AtomicLong(-1);
        WaitUtil waitUtil = new WaitUtil(slept::set);

        Duration duration = waitUtil.waitCentiseconds("00000150");
        assertThat(duration).isEqualTo(Duration.ofMillis(1500));
        assertThat(slept.get()).isEqualTo(1500L);
    }

    @Test
    void skipsSleepWhenCentisecondsIsZero() {
        AtomicLong slept = new AtomicLong(-1);
        WaitUtil waitUtil = new WaitUtil(slept::set);

        Duration duration = waitUtil.waitCentiseconds(0L);
        assertThat(duration).isEqualTo(Duration.ZERO);
        assertThat(slept.get()).isEqualTo(-1L);
    }

    @Test
    void rejectsNegativeAndBlankInputs() {
        WaitUtil waitUtil = new WaitUtil(ms -> {});
        assertThatThrownBy(() -> waitUtil.waitCentiseconds(-5L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> waitUtil.waitCentiseconds("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
