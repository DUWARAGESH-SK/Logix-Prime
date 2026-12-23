package com.logixprime.sim.model;

/**
 * Mutable per-product inventory tracking inside {@code SimEngine}.
 * Maintains exact conservation invariant:
 * {@code openingStock + goodUnitsReceived == onHand + unitsLoadedOut}
 * and {@code 0 <= reserved <= onHand}.
 */
public final class InventoryState {
    private final String productId;
    private final int openingStock;
    private int onHand;
    private int reserved;
    private int goodUnitsReceived;
    private int defectiveUnitsRejected;
    private int unitsLoadedOut;

    public InventoryState(String productId, int openingStock) {
        if (openingStock < 0) {
            throw new IllegalArgumentException("openingStock cannot be negative: " + openingStock);
        }
        this.productId = productId;
        this.openingStock = openingStock;
        this.onHand = openingStock;
        this.reserved = 0;
        this.goodUnitsReceived = 0;
        this.defectiveUnitsRejected = 0;
        this.unitsLoadedOut = 0;
    }

    public String getProductId() {
        return productId;
    }

    public int getOpeningStock() {
        return openingStock;
    }

    public int getOnHand() {
        return onHand;
    }

    public int getReserved() {
        return reserved;
    }

    public int getAvailable() {
        return onHand - reserved;
    }

    public int getGoodUnitsReceived() {
        return goodUnitsReceived;
    }

    public int getDefectiveUnitsRejected() {
        return defectiveUnitsRejected;
    }

    public int getUnitsLoadedOut() {
        return unitsLoadedOut;
    }

    public boolean canReserve(int quantity) {
        return quantity > 0 && getAvailable() >= quantity;
    }

    public void reserve(int quantity) {
        if (!canReserve(quantity)) {
            throw new IllegalStateException("Cannot reserve " + quantity + " of " + productId
                    + " (available=" + getAvailable() + ")");
        }
        reserved = Math.addExact(reserved, quantity);
    }

    public void release(int quantity) {
        if (quantity <= 0 || quantity > reserved) {
            throw new IllegalStateException("Cannot release " + quantity + " of " + productId
                    + " (reserved=" + reserved + ")");
        }
        reserved -= quantity;
    }

    public void loadOut(int quantity) {
        if (quantity <= 0 || quantity > reserved || quantity > onHand) {
            throw new IllegalStateException("Cannot load out " + quantity + " of " + productId
                    + " (reserved=" + reserved + ", onHand=" + onHand + ")");
        }
        reserved -= quantity;
        onHand -= quantity;
        unitsLoadedOut = Math.addExact(unitsLoadedOut, quantity);
    }

    public void receive(int goodUnits, int defectiveUnits) {
        if (goodUnits < 0 || defectiveUnits < 0) {
            throw new IllegalArgumentException("Received units cannot be negative");
        }
        onHand = Math.addExact(onHand, goodUnits);
        goodUnitsReceived = Math.addExact(goodUnitsReceived, goodUnits);
        defectiveUnitsRejected = Math.addExact(defectiveUnitsRejected, defectiveUnits);
    }
}
