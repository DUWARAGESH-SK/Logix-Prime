package com.logixprime.sim.model;

import java.util.Objects;

/**
 * Fixed-transit-time destination used in Phase 1 before map routing is introduced.
 */
public record Destination(
        String id,
        String name,
        int transitTicks
) {
    public Destination {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        if (id.isBlank()) {
            throw new IllegalArgumentException("Destination id must not be blank");
        }
        if (transitTicks < 1) {
            throw new IllegalArgumentException("transitTicks must be at least 1");
        }
    }
}
