package com.logixprime.sim.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Mutable order entity managed by {@code SimEngine}.
 * Records its complete state history to guarantee strict lifecycle integrity.
 */
public final class Order {
    private final String id;
    private final String productId;
    private final String destinationId;
    private final int quantity;
    private final long price;
    private final long penalty;
    private final long offeredTick;
    private final long offerExpiryTick;
    private final long deadlineTick;
    private final int transitTicks;

    private OrderStatus status;
    private boolean late;
    private long nextTransitionTick;
    private long deliveredTick = -1L;
    private long invoicedTick = -1L;
    private long invoiceDueTick = -1L;
    private long paidTick = -1L;
    private long paidAmount = 0L;
    private final List<OrderStatus> stateHistory = new ArrayList<>();

    public Order(
            String id,
            String productId,
            String destinationId,
            int quantity,
            long price,
            long penalty,
            long offeredTick,
            long offerExpiryTick,
            long deadlineTick,
            int transitTicks
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.productId = Objects.requireNonNull(productId, "productId");
        this.destinationId = Objects.requireNonNull(destinationId, "destinationId");
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        if (price < 0 || penalty < 0) {
            throw new IllegalArgumentException("price and penalty cannot be negative");
        }
        if (transitTicks < 1) {
            throw new IllegalArgumentException("transitTicks must be at least 1");
        }
        this.quantity = quantity;
        this.price = price;
        this.penalty = penalty;
        this.offeredTick = offeredTick;
        this.offerExpiryTick = offerExpiryTick;
        this.deadlineTick = deadlineTick;
        this.transitTicks = transitTicks;
        this.status = OrderStatus.OFFERED;
        this.late = false;
        this.nextTransitionTick = -1L;
        this.stateHistory.add(OrderStatus.OFFERED);
    }

    public void transitionTo(OrderStatus next) {
        if (!status.canTransitionTo(next)) {
            throw new IllegalStateException("Illegal order transition for " + id + ": " + status + " -> " + next);
        }
        this.status = next;
        this.stateHistory.add(next);
    }

    public String getId() {
        return id;
    }

    public String getProductId() {
        return productId;
    }

    public String getDestinationId() {
        return destinationId;
    }

    public int getQuantity() {
        return quantity;
    }

    public long getPrice() {
        return price;
    }

    public long getPenalty() {
        return penalty;
    }

    public long getOfferedTick() {
        return offeredTick;
    }

    public long getOfferExpiryTick() {
        return offerExpiryTick;
    }

    public long getDeadlineTick() {
        return deadlineTick;
    }

    public int getTransitTicks() {
        return transitTicks;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public boolean isLate() {
        return late;
    }

    public void markLate() {
        this.late = true;
    }

    public long getNextTransitionTick() {
        return nextTransitionTick;
    }

    public void setNextTransitionTick(long nextTransitionTick) {
        this.nextTransitionTick = nextTransitionTick;
    }

    public long getDeliveredTick() {
        return deliveredTick;
    }

    public void setDeliveredTick(long deliveredTick) {
        this.deliveredTick = deliveredTick;
    }

    public long getInvoicedTick() {
        return invoicedTick;
    }

    public void setInvoicedTick(long invoicedTick) {
        this.invoicedTick = invoicedTick;
    }

    public long getInvoiceDueTick() {
        return invoiceDueTick;
    }

    public void setInvoiceDueTick(long invoiceDueTick) {
        this.invoiceDueTick = invoiceDueTick;
    }

    public long getPaidTick() {
        return paidTick;
    }

    public void setPaidTick(long paidTick) {
        this.paidTick = paidTick;
    }

    public long getPaidAmount() {
        return paidAmount;
    }

    public void setPaidAmount(long paidAmount) {
        this.paidAmount = paidAmount;
    }

    public List<OrderStatus> getStateHistory() {
        return Collections.unmodifiableList(stateHistory);
    }

    public long computeInvoicePayout() {
        if (!late) {
            return price;
        }
        return Math.max(0L, price - penalty);
    }
}
