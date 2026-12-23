package com.logixprime.sim;

/**
 * Deterministic 64-bit SplitMix64 pseudorandom number generator.
 * Its entire state is a single {@code long}, allowing exact snapshots and mid-run branching.
 */
public final class SplitMix64 {
    private long state;

    public SplitMix64(long seed) {
        this.state = seed;
    }

    public long getState() {
        return state;
    }

    public void setState(long state) {
        this.state = state;
    }

    public SplitMix64 copy() {
        return new SplitMix64(this.state);
    }

    public long nextLong() {
        long z = (state += 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /**
     * Returns a uniformly distributed int in {@code [0, bound)}.
     */
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound must be positive: " + bound);
        }
        long threshold = (1L << 32) % bound;
        while (true) {
            long r = nextLong() & 0xFFFFFFFFL;
            if (r >= threshold) {
                return (int) (r % bound);
            }
        }
    }

    /**
     * Returns a uniformly distributed int in {@code [minInclusive, maxInclusive]}.
     */
    public int nextIntInclusive(int minInclusive, int maxInclusive) {
        if (minInclusive > maxInclusive) {
            throw new IllegalArgumentException("min > max: " + minInclusive + " > " + maxInclusive);
        }
        if (minInclusive == maxInclusive) {
            return minInclusive;
        }
        int span = Math.addExact(maxInclusive - minInclusive, 1);
        return minInclusive + nextInt(span);
    }

    /**
     * Returns a uniformly distributed long in {@code [minInclusive, maxInclusive]}.
     */
    public long nextLongInclusive(long minInclusive, long maxInclusive) {
        if (minInclusive > maxInclusive) {
            throw new IllegalArgumentException("min > max: " + minInclusive + " > " + maxInclusive);
        }
        if (minInclusive == maxInclusive) {
            return minInclusive;
        }
        long range = maxInclusive - minInclusive + 1;
        if (range <= 0) {
            // Fallback for extreme ranges overflowing signed long
            long v;
            do {
                v = nextLong();
            } while (v < minInclusive || v > maxInclusive);
            return v;
        }
        long r = Math.floorMod(nextLong(), range);
        return minInclusive + r;
    }
}
