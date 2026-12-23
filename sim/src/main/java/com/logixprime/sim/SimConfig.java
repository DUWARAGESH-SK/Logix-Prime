package com.logixprime.sim;

import com.logixprime.sim.model.Destination;
import com.logixprime.sim.model.PriceBreak;
import com.logixprime.sim.model.Product;
import com.logixprime.sim.model.Supplier;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Immutable simulation configuration for Phase 1.
 * All money fields are {@code long} minor units (e.g., cents); durations are integer ticks (hours).
 */
public final class SimConfig {
    private final long openingCash;
    private final Map<String, Product> products;
    private final Map<String, Supplier> suppliers;
    private final Map<String, Destination> destinations;
    private final Map<String, Integer> openingStock;

    private final int pickDurationTicks;
    private final int loadDurationTicks;
    private final int dispatchDelayTicks;
    private final int invoicePaymentTermTicks;

    private final int offersPerDay;
    private final int offerExpiryTicks;
    private final int minOrderQuantity;
    private final int maxOrderQuantity;
    private final long minUnitMarginMinor;
    private final long maxUnitMarginMinor;
    private final int minDeadlineSlackTicks;
    private final int maxDeadlineSlackTicks;
    private final int penaltyRateMinBps;
    private final int penaltyRateMaxBps;

    private SimConfig(Builder b) {
        if (b.products.isEmpty()) {
            throw new IllegalArgumentException("At least one product is required");
        }
        if (b.destinations.isEmpty()) {
            throw new IllegalArgumentException("At least one destination is required");
        }
        if (b.pickDurationTicks < 1 || b.loadDurationTicks < 1 || b.dispatchDelayTicks < 1) {
            throw new IllegalArgumentException("Pick, load, and dispatch durations must be >= 1 tick");
        }
        if (b.invoicePaymentTermTicks < 0) {
            throw new IllegalArgumentException("invoicePaymentTermTicks cannot be negative");
        }
        if (b.offersPerDay < 0) {
            throw new IllegalArgumentException("offersPerDay cannot be negative");
        }
        if (b.offerExpiryTicks < 1) {
            throw new IllegalArgumentException("offerExpiryTicks must be >= 1");
        }
        if (b.minOrderQuantity < 1 || b.maxOrderQuantity < b.minOrderQuantity) {
            throw new IllegalArgumentException("Invalid order quantity range");
        }
        if (b.minDeadlineSlackTicks < 0 || b.maxDeadlineSlackTicks < b.minDeadlineSlackTicks) {
            throw new IllegalArgumentException("Invalid deadline slack range");
        }
        if (b.penaltyRateMinBps < 0 || b.penaltyRateMaxBps < b.penaltyRateMinBps) {
            throw new IllegalArgumentException("Invalid penalty rate bps range");
        }

        this.openingCash = b.openingCash;
        this.products = Collections.unmodifiableMap(new TreeMap<>(b.products));
        this.suppliers = Collections.unmodifiableMap(new TreeMap<>(b.suppliers));
        this.destinations = Collections.unmodifiableMap(new TreeMap<>(b.destinations));
        TreeMap<String, Integer> stock = new TreeMap<>();
        for (String productId : this.products.keySet()) {
            int qty = b.openingStock.getOrDefault(productId, 0);
            if (qty < 0) {
                throw new IllegalArgumentException("Opening stock cannot be negative for " + productId);
            }
            stock.put(productId, qty);
        }
        this.openingStock = Collections.unmodifiableMap(stock);

        this.pickDurationTicks = b.pickDurationTicks;
        this.loadDurationTicks = b.loadDurationTicks;
        this.dispatchDelayTicks = b.dispatchDelayTicks;
        this.invoicePaymentTermTicks = b.invoicePaymentTermTicks;

        this.offersPerDay = b.offersPerDay;
        this.offerExpiryTicks = b.offerExpiryTicks;
        this.minOrderQuantity = b.minOrderQuantity;
        this.maxOrderQuantity = b.maxOrderQuantity;
        this.minUnitMarginMinor = b.minUnitMarginMinor;
        this.maxUnitMarginMinor = b.maxUnitMarginMinor;
        this.minDeadlineSlackTicks = b.minDeadlineSlackTicks;
        this.maxDeadlineSlackTicks = b.maxDeadlineSlackTicks;
        this.penaltyRateMinBps = b.penaltyRateMinBps;
        this.penaltyRateMaxBps = b.penaltyRateMaxBps;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static SimConfig defaultConfig() {
        return builder()
                .openingCash(500_000L)
                .addProduct(new Product("P-GRAIN", "Grain", 2L))
                .addProduct(new Product("P-STEEL", "Steel", 5L))
                .addProduct(new Product("P-ELEC", "Electronics", 10L))
                .openingStock("P-GRAIN", 200)
                .openingStock("P-STEEL", 120)
                .openingStock("P-ELEC", 60)
                .addSupplier(new Supplier(
                        "S-GRAIN-1", "Valley Farms", "P-GRAIN", 100L,
                        24, 48, 0, 300,
                        List.of(new PriceBreak(100, 90L), new PriceBreak(250, 82L))
                ))
                .addSupplier(new Supplier(
                        "S-STEEL-1", "Ironworks Co", "P-STEEL", 260L,
                        36, 72, 0, 200,
                        List.of(new PriceBreak(50, 240L), new PriceBreak(150, 220L))
                ))
                .addSupplier(new Supplier(
                        "S-ELEC-1", "Circuit Hub", "P-ELEC", 600L,
                        48, 96, 100, 500,
                        List.of(new PriceBreak(40, 560L), new PriceBreak(100, 520L))
                ))
                .addDestination(new Destination("D-NORTH", "Northport", 12))
                .addDestination(new Destination("D-EAST", "Eastgate", 18))
                .addDestination(new Destination("D-SOUTH", "Southbay", 24))
                .addDestination(new Destination("D-WEST", "Westford", 16))
                .addDestination(new Destination("D-CORE", "Midtown", 8))
                .pickDurationTicks(2)
                .loadDurationTicks(2)
                .dispatchDelayTicks(1)
                .invoicePaymentTermTicks(24)
                .offersPerDay(3)
                .offerExpiryTicks(48)
                .minOrderQuantity(10)
                .maxOrderQuantity(45)
                .minUnitMarginMinor(60L)
                .maxUnitMarginMinor(180L)
                .minDeadlineSlackTicks(12)
                .maxDeadlineSlackTicks(48)
                .penaltyRateMinBps(1500)
                .penaltyRateMaxBps(4000)
                .build();
    }

    public long getOpeningCash() {
        return openingCash;
    }

    public Map<String, Product> getProducts() {
        return products;
    }

    public Map<String, Supplier> getSuppliers() {
        return suppliers;
    }

    public Map<String, Destination> getDestinations() {
        return destinations;
    }

    public Map<String, Integer> getOpeningStock() {
        return openingStock;
    }

    public int getPickDurationTicks() {
        return pickDurationTicks;
    }

    public int getLoadDurationTicks() {
        return loadDurationTicks;
    }

    public int getDispatchDelayTicks() {
        return dispatchDelayTicks;
    }

    public int getInvoicePaymentTermTicks() {
        return invoicePaymentTermTicks;
    }

    public int getOffersPerDay() {
        return offersPerDay;
    }

    public int getOfferExpiryTicks() {
        return offerExpiryTicks;
    }

    public int getMinOrderQuantity() {
        return minOrderQuantity;
    }

    public int getMaxOrderQuantity() {
        return maxOrderQuantity;
    }

    public long getMinUnitMarginMinor() {
        return minUnitMarginMinor;
    }

    public long getMaxUnitMarginMinor() {
        return maxUnitMarginMinor;
    }

    public int getMinDeadlineSlackTicks() {
        return minDeadlineSlackTicks;
    }

    public int getMaxDeadlineSlackTicks() {
        return maxDeadlineSlackTicks;
    }

    public int getPenaltyRateMinBps() {
        return penaltyRateMinBps;
    }

    public int getPenaltyRateMaxBps() {
        return penaltyRateMaxBps;
    }

    public static final class Builder {
        private long openingCash = 100_000L;
        private final Map<String, Product> products = new TreeMap<>();
        private final Map<String, Supplier> suppliers = new TreeMap<>();
        private final Map<String, Destination> destinations = new TreeMap<>();
        private final Map<String, Integer> openingStock = new TreeMap<>();

        private int pickDurationTicks = 2;
        private int loadDurationTicks = 2;
        private int dispatchDelayTicks = 1;
        private int invoicePaymentTermTicks = 24;

        private int offersPerDay = 2;
        private int offerExpiryTicks = 48;
        private int minOrderQuantity = 5;
        private int maxOrderQuantity = 25;
        private long minUnitMarginMinor = 50L;
        private long maxUnitMarginMinor = 150L;
        private int minDeadlineSlackTicks = 12;
        private int maxDeadlineSlackTicks = 48;
        private int penaltyRateMinBps = 1000;
        private int penaltyRateMaxBps = 3500;

        public Builder openingCash(long openingCash) {
            this.openingCash = openingCash;
            return this;
        }

        public Builder addProduct(Product product) {
            Objects.requireNonNull(product, "product");
            this.products.put(product.id(), product);
            return this;
        }

        public Builder addSupplier(Supplier supplier) {
            Objects.requireNonNull(supplier, "supplier");
            this.suppliers.put(supplier.id(), supplier);
            return this;
        }

        public Builder addDestination(Destination destination) {
            Objects.requireNonNull(destination, "destination");
            this.destinations.put(destination.id(), destination);
            return this;
        }

        public Builder openingStock(String productId, int quantity) {
            Objects.requireNonNull(productId, "productId");
            this.openingStock.put(productId, quantity);
            return this;
        }

        public Builder pickDurationTicks(int ticks) {
            this.pickDurationTicks = ticks;
            return this;
        }

        public Builder loadDurationTicks(int ticks) {
            this.loadDurationTicks = ticks;
            return this;
        }

        public Builder dispatchDelayTicks(int ticks) {
            this.dispatchDelayTicks = ticks;
            return this;
        }

        public Builder invoicePaymentTermTicks(int ticks) {
            this.invoicePaymentTermTicks = ticks;
            return this;
        }

        public Builder offersPerDay(int offersPerDay) {
            this.offersPerDay = offersPerDay;
            return this;
        }

        public Builder offerExpiryTicks(int offerExpiryTicks) {
            this.offerExpiryTicks = offerExpiryTicks;
            return this;
        }

        public Builder minOrderQuantity(int minOrderQuantity) {
            this.minOrderQuantity = minOrderQuantity;
            return this;
        }

        public Builder maxOrderQuantity(int maxOrderQuantity) {
            this.maxOrderQuantity = maxOrderQuantity;
            return this;
        }

        public Builder minUnitMarginMinor(long minUnitMarginMinor) {
            this.minUnitMarginMinor = minUnitMarginMinor;
            return this;
        }

        public Builder maxUnitMarginMinor(long maxUnitMarginMinor) {
            this.maxUnitMarginMinor = maxUnitMarginMinor;
            return this;
        }

        public Builder minDeadlineSlackTicks(int minDeadlineSlackTicks) {
            this.minDeadlineSlackTicks = minDeadlineSlackTicks;
            return this;
        }

        public Builder maxDeadlineSlackTicks(int maxDeadlineSlackTicks) {
            this.maxDeadlineSlackTicks = maxDeadlineSlackTicks;
            return this;
        }

        public Builder penaltyRateMinBps(int penaltyRateMinBps) {
            this.penaltyRateMinBps = penaltyRateMinBps;
            return this;
        }

        public Builder penaltyRateMaxBps(int penaltyRateMaxBps) {
            this.penaltyRateMaxBps = penaltyRateMaxBps;
            return this;
        }

        public SimConfig build() {
            return new SimConfig(this);
        }
    }
}
