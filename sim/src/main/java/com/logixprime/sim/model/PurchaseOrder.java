package com.logixprime.sim.model;

import java.util.Objects;

/**
 * Mutable purchase order entity tracking incoming supplier deliveries.
 */
public final class PurchaseOrder {
    private final String id;
    private final String supplierId;
    private final String productId;
    private final int quantity;
    private final long unitPrice;
    private final long totalCost;
    private final long placedTick;
    private final long dueTick;
    private final boolean triggeredByReorder;

    private PurchaseOrderStatus status;
    private long receivedTick = -1L;
    private int goodUnitsReceived = 0;
    private int defectiveUnits = 0;
    private long refundAmount = 0L;

    public PurchaseOrder(
            String id,
            String supplierId,
            String productId,
            int quantity,
            long unitPrice,
            long placedTick,
            long dueTick,
            boolean triggeredByReorder
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.supplierId = Objects.requireNonNull(supplierId, "supplierId");
        this.productId = Objects.requireNonNull(productId, "productId");
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        if (unitPrice < 0) {
            throw new IllegalArgumentException("unitPrice cannot be negative");
        }
        if (dueTick <= placedTick) {
            throw new IllegalArgumentException("dueTick must be after placedTick");
        }
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.totalCost = Math.multiplyExact((long) quantity, unitPrice);
        this.placedTick = placedTick;
        this.dueTick = dueTick;
        this.triggeredByReorder = triggeredByReorder;
        this.status = PurchaseOrderStatus.IN_TRANSIT;
    }

    public void markReceived(long tick, int goodUnits, int defectiveUnits, long refundAmount) {
        if (this.status == PurchaseOrderStatus.RECEIVED) {
            throw new IllegalStateException("PurchaseOrder already received: " + id);
        }
        if (goodUnits + defectiveUnits != quantity || goodUnits < 0 || defectiveUnits < 0) {
            throw new IllegalArgumentException("good + defective must equal PO quantity");
        }
        this.status = PurchaseOrderStatus.RECEIVED;
        this.receivedTick = tick;
        this.goodUnitsReceived = goodUnits;
        this.defectiveUnits = defectiveUnits;
        this.refundAmount = refundAmount;
    }

    public String getId() {
        return id;
    }

    public String getSupplierId() {
        return supplierId;
    }

    public String getProductId() {
        return productId;
    }

    public int getQuantity() {
        return quantity;
    }

    public long getUnitPrice() {
        return unitPrice;
    }

    public long getTotalCost() {
        return totalCost;
    }

    public long getPlacedTick() {
        return placedTick;
    }

    public long getDueTick() {
        return dueTick;
    }

    public boolean isTriggeredByReorder() {
        return triggeredByReorder;
    }

    public PurchaseOrderStatus getStatus() {
        return status;
    }

    public long getReceivedTick() {
        return receivedTick;
    }

    public int getGoodUnitsReceived() {
        return goodUnitsReceived;
    }

    public int getDefectiveUnits() {
        return defectiveUnits;
    }

    public long getRefundAmount() {
        return refundAmount;
    }
}
