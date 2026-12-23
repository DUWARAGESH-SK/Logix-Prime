package com.logixprime.sim.model;

import java.util.Objects;

/**
 * A tradeable product in the simulation. Money values are long minor units.
 */
public record Product(
        String id,
        String name,
        long holdingCostPerUnitPerDay
) {
    public Product {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        if (id.isBlank()) {
            throw new IllegalArgumentException("Product id must not be blank");
        }
        if (holdingCostPerUnitPerDay < 0) {
            throw new IllegalArgumentException("holdingCostPerUnitPerDay cannot be negative");
        }
    }
}
