package com.logixprime.sim;

/**
 * Discrete simulation clock. One tick represents one simulated hour; 24 ticks make a day.
 */
public final class Clock {
    public static final int TICKS_PER_DAY = 24;

    private long tick;

    public Clock() {
        this(0L);
    }

    public Clock(long initialTick) {
        if (initialTick < 0) {
            throw new IllegalArgumentException("tick cannot be negative: " + initialTick);
        }
        this.tick = initialTick;
    }

    public long tick() {
        return tick;
    }

    public long day() {
        return tick / TICKS_PER_DAY;
    }

    public int hourOfDay() {
        return (int) (tick % TICKS_PER_DAY);
    }

    public boolean isDayEnd() {
        return tick > 0 && tick % TICKS_PER_DAY == 0;
    }

    long advance() {
        tick = Math.incrementExact(tick);
        return tick;
    }
}
