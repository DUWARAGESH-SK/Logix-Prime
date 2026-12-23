package com.logixprime.sim;

/**
 * Deterministic 64-bit FNV-1a-based state hasher with SplitMix64 finalizer.
 * Avoids JVM-dependent identity hashes so identical runs yield identical hashes.
 */
public final class StateHasher {
    private static final long FNV_OFFSET_BASIS = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    private long hash = FNV_OFFSET_BASIS;

    public StateHasher addByte(byte b) {
        hash ^= (b & 0xFFL);
        hash *= FNV_PRIME;
        return this;
    }

    public StateHasher addBoolean(boolean value) {
        return addByte(value ? (byte) 1 : (byte) 0);
    }

    public StateHasher addInt(int value) {
        for (int i = 0; i < 4; i++) {
            addByte((byte) ((value >>> (i * 8)) & 0xFF));
        }
        return this;
    }

    public StateHasher addLong(long value) {
        for (int i = 0; i < 8; i++) {
            addByte((byte) ((value >>> (i * 8)) & 0xFF));
        }
        return this;
    }

    public StateHasher addString(String value) {
        if (value == null) {
            return addInt(-1);
        }
        addInt(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            addByte((byte) (c & 0xFF));
            addByte((byte) ((c >>> 8) & 0xFF));
        }
        return this;
    }

    public long finish() {
        long z = hash;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
