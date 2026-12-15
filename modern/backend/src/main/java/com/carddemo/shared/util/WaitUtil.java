package com.carddemo.shared.util;

import java.time.Duration;

/**
 * Replaces COBOL {@code COBSWAIT.cbl} and HLASM {@code app/asm/MVSWAIT.asm}
 * ({@code STIMER WAIT,BINTVL=} in centiseconds, where 1 centisecond = 10 ms).
 */
public class WaitUtil {

    @FunctionalInterface
    public interface Sleeper {
        void sleepMillis(long millis) throws InterruptedException;
    }

    private static final WaitUtil DEFAULT_INSTANCE = new WaitUtil(Thread::sleep);

    private final Sleeper sleeper;

    public WaitUtil(Sleeper sleeper) {
        this.sleeper = sleeper;
    }

    public static WaitUtil defaultInstance() {
        return DEFAULT_INSTANCE;
    }

    /**
     * Parses an 8-character {@code PIC X(8)} SYSIN wait parameter (centiseconds) from {@code COBSWAIT.cbl}.
     */
    public static long parseCentiseconds(String parmValue) {
        if (parmValue == null || parmValue.isBlank()) {
            throw new IllegalArgumentException("Wait parameter must not be blank");
        }
        long value = Long.parseLong(parmValue.trim());
        if (value < 0) {
            throw new IllegalArgumentException("Wait centiseconds must be non-negative: " + value);
        }
        return value;
    }

    public static Duration toDuration(long centiseconds) {
        if (centiseconds < 0) {
            throw new IllegalArgumentException("Wait centiseconds must be non-negative: " + centiseconds);
        }
        return Duration.ofMillis(Math.multiplyExact(centiseconds, 10L));
    }

    public Duration waitCentiseconds(long centiseconds) {
        Duration duration = toDuration(centiseconds);
        long millis = duration.toMillis();
        if (millis > 0) {
            try {
                sleeper.sleepMillis(millis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Wait interrupted after requesting " + millis + " ms", ex);
            }
        }
        return duration;
    }

    public Duration waitCentiseconds(String parmValue) {
        return waitCentiseconds(parseCentiseconds(parmValue));
    }
}
