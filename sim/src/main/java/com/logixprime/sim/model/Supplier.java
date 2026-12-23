package com.logixprime.sim.model;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Supplier definition for a product with lead-time variance, defect rate range (in bps),
 * and optional volume price breaks.
 */
public record Supplier(
        String id,
        String name,
        String productId,
        long baseUnitPrice,
        int minLeadTimeTicks,
        int maxLeadTimeTicks,
        int minDefectRateBps,
        int maxDefectRateBps,
        List<PriceBreak> priceBreaks
) {
    public Supplier {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(productId, "productId");
        if (id.isBlank()) {
            throw new IllegalArgumentException("Supplier id must not be blank");
        }
        if (baseUnitPrice < 0) {
            throw new IllegalArgumentException("baseUnitPrice cannot be negative");
        }
        if (minLeadTimeTicks < 1 || maxLeadTimeTicks < minLeadTimeTicks) {
            throw new IllegalArgumentException("Invalid lead time ticks range");
        }
        if (minDefectRateBps < 0 || maxDefectRateBps < minDefectRateBps || maxDefectRateBps > 10_000) {
            throw new IllegalArgumentException("Invalid defect rate bps range");
        }
        priceBreaks = priceBreaks == null
                ? List.of()
                : priceBreaks.stream()
                        .sorted(Comparator.comparingInt(PriceBreak::minQuantity).reversed())
                        .toList();
    }

    public Supplier(
            String id,
            String name,
            String productId,
            long baseUnitPrice,
            int minLeadTimeTicks,
            int maxLeadTimeTicks,
            int minDefectRateBps,
            int maxDefectRateBps
    ) {
        this(id, name, productId, baseUnitPrice, minLeadTimeTicks, maxLeadTimeTicks,
                minDefectRateBps, maxDefectRateBps, List.of());
    }

    public long unitPriceFor(int quantity) {
        for (PriceBreak tier : priceBreaks) {
            if (quantity >= tier.minQuantity()) {
                return tier.unitPrice();
            }
        }
        return baseUnitPrice;
    }
}
