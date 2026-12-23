package com.logixprime.sim;

import com.logixprime.sim.command.AcceptOrderCommand;
import com.logixprime.sim.command.AllocateOrderCommand;
import com.logixprime.sim.command.CancelOrderCommand;
import com.logixprime.sim.command.Command;
import com.logixprime.sim.command.CommandLogEntry;
import com.logixprime.sim.command.CommandResult;
import com.logixprime.sim.command.PlacePurchaseOrderCommand;
import com.logixprime.sim.command.RemoveReorderRuleCommand;
import com.logixprime.sim.command.SetReorderRuleCommand;
import com.logixprime.sim.event.Event;
import com.logixprime.sim.event.HoldingCostChargedEvent;
import com.logixprime.sim.event.InvoicePaidEvent;
import com.logixprime.sim.event.OrderCancelledEvent;
import com.logixprime.sim.event.OrderExpiredEvent;
import com.logixprime.sim.event.OrderLateFlaggedEvent;
import com.logixprime.sim.event.OrderOfferedEvent;
import com.logixprime.sim.event.OrderStateChangedEvent;
import com.logixprime.sim.event.PurchaseOrderPlacedEvent;
import com.logixprime.sim.event.PurchaseOrderReceivedEvent;
import com.logixprime.sim.event.ReorderSkippedEvent;
import com.logixprime.sim.event.ReorderTriggeredEvent;
import com.logixprime.sim.model.Destination;
import com.logixprime.sim.model.InventoryState;
import com.logixprime.sim.model.LedgerEntry;
import com.logixprime.sim.model.LedgerEntryType;
import com.logixprime.sim.model.Order;
import com.logixprime.sim.model.OrderStatus;
import com.logixprime.sim.model.Product;
import com.logixprime.sim.model.PurchaseOrder;
import com.logixprime.sim.model.PurchaseOrderStatus;
import com.logixprime.sim.model.ReorderRule;
import com.logixprime.sim.model.Supplier;
import com.logixprime.sim.snapshot.InventorySnapshot;
import com.logixprime.sim.snapshot.LedgerEntrySnapshot;
import com.logixprime.sim.snapshot.OrderSnapshot;
import com.logixprime.sim.snapshot.PurchaseOrderSnapshot;
import com.logixprime.sim.snapshot.ReorderRuleSnapshot;
import com.logixprime.sim.snapshot.Snapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Deterministic, headless Phase 1 logistics simulation engine.
 *
 * <p>Contains zero Android, libGDX, or system-clock dependencies.
 * All maps/sets are processed in sorted ID order to guarantee cross-run determinism.
 */
public final class SimEngine {
    private final SimConfig config;
    private final Clock clock;
    private final SplitMix64 rng;
    private final long openingCash;

    private long cash;
    private long ledgerSum;
    private long nextOrderSeq = 1L;
    private long nextPoSeq = 1L;
    private long nextLedgerSeq = 1L;

    private final List<String> productIds;
    private final List<String> destinationIds;
    private final Map<String, InventoryState> inventory = new TreeMap<>();
    private final Map<String, Integer> onOrderByProduct = new TreeMap<>();
    private final Map<String, Order> orders = new TreeMap<>();
    private final Set<String> activeOrderIds = new TreeSet<>();
    private final Map<String, PurchaseOrder> purchaseOrders = new TreeMap<>();
    private final Set<String> openPoIds = new TreeSet<>();
    private final Map<String, ReorderRule> reorderRules = new TreeMap<>();
    private final List<LedgerEntry> ledger = new ArrayList<>();
    private final List<Event> pendingCommandEvents = new ArrayList<>();
    private final List<CommandLogEntry> commandLog = new ArrayList<>();
    private final boolean recordCommandLog;

    public SimEngine(long seed, SimConfig config) {
        this(seed, config, false);
    }

    public SimEngine(long seed, SimConfig config, boolean recordCommandLog) {
        this.config = Objects.requireNonNull(config, "config");
        this.clock = new Clock(0L);
        this.rng = new SplitMix64(seed);
        this.openingCash = config.getOpeningCash();
        this.cash = openingCash;
        this.ledgerSum = 0L;
        this.recordCommandLog = recordCommandLog;

        this.productIds = List.copyOf(new TreeSet<>(config.getProducts().keySet()));
        this.destinationIds = List.copyOf(new TreeSet<>(config.getDestinations().keySet()));

        for (String productId : productIds) {
            int opening = config.getOpeningStock().getOrDefault(productId, 0);
            inventory.put(productId, new InventoryState(productId, opening));
            onOrderByProduct.put(productId, 0);
        }
    }

    public SimConfig getConfig() {
        return config;
    }

    public long currentTick() {
        return clock.tick();
    }

    public long currentDay() {
        return clock.day();
    }

    public long currentCash() {
        return cash;
    }

    public long getRngState() {
        return rng.getState();
    }

    /**
     * Returns a copy of the engine's RNG for mid-run inspection or branching verification (T04).
     */
    public SplitMix64 copyRng() {
        return rng.copy();
    }

    public List<CommandLogEntry> getCommandLog() {
        return Collections.unmodifiableList(commandLog);
    }

    /**
     * Injects a deterministic contract offer (useful for scripted scenarios and unit tests).
     * Returns the assigned order ID.
     */
    public String addContractOffer(
            String productId,
            String destinationId,
            int quantity,
            long price,
            long penalty,
            long offerExpiryTick,
            long deadlineTick
    ) {
        if (!config.getProducts().containsKey(productId)) {
            throw new IllegalArgumentException("Unknown product: " + productId);
        }
        Destination dest = config.getDestinations().get(destinationId);
        if (dest == null) {
            throw new IllegalArgumentException("Unknown destination: " + destinationId);
        }
        String orderId = createOrder(productId, destinationId, quantity, price, penalty,
                offerExpiryTick, deadlineTick, dest.transitTicks(), pendingCommandEvents);
        return orderId;
    }

    /**
     * Validates and applies a player/bot command.
     * Rejected commands never mutate simulation state, RNG, counters, or ledger.
     */
    public CommandResult apply(Command command) {
        CommandResult result;
        if (command == null) {
            result = CommandResult.reject("Command must not be null");
        } else if (command instanceof AcceptOrderCommand c) {
            result = handleAcceptOrder(c);
        } else if (command instanceof AllocateOrderCommand c) {
            result = handleAllocateOrder(c);
        } else if (command instanceof CancelOrderCommand c) {
            result = handleCancelOrder(c);
        } else if (command instanceof PlacePurchaseOrderCommand c) {
            result = handlePlacePurchaseOrder(c);
        } else if (command instanceof SetReorderRuleCommand c) {
            result = handleSetReorderRule(c);
        } else if (command instanceof RemoveReorderRuleCommand c) {
            result = handleRemoveReorderRule(c);
        } else {
            result = CommandResult.reject("Unsupported command: " + command.getClass().getSimpleName());
        }

        if (recordCommandLog) {
            commandLog.add(new CommandLogEntry(clock.tick(), command, result.accepted(), result.reason()));
        }
        return result;
    }

    /**
     * Advances the simulation by exactly one tick (one simulated hour).
     */
    public List<Event> tick() {
        List<Event> events = new ArrayList<>();
        if (!pendingCommandEvents.isEmpty()) {
            events.addAll(pendingCommandEvents);
            pendingCommandEvents.clear();
        }

        long now = clock.advance();

        // 1. Receive purchase orders that are due.
        receiveDuePurchaseOrders(now, events);

        // 2. Progress picking, loading, dispatch, transit, delivery, and invoicing.
        progressOrders(now, events);

        // 3. Settle due invoices (and supplier bills when deferred bills exist).
        settleDueInvoices(now, events);

        // 4. Expire old offers and flag late orders.
        expireOffersAndFlagLateOrders(now, events);

        // 5. At day end, charge holding costs, apply reorder rules, and offer new contracts.
        if (clock.isDayEnd()) {
            chargeHoldingCosts(now, clock.day(), events);
            applyReorderRules(now, events);
            generateDailyOffers(now, events);
        }

        return events;
    }

    /**
     * Returns any command-side events produced since the previous {@link #tick()} call
     * and clears the pending buffer.
     */
    public List<Event> drainPendingEvents() {
        if (pendingCommandEvents.isEmpty()) {
            return List.of();
        }
        List<Event> drained = List.copyOf(pendingCommandEvents);
        pendingCommandEvents.clear();
        return drained;
    }

    public Snapshot snapshot() {
        Map<String, InventorySnapshot> invSnap = new TreeMap<>();
        for (Map.Entry<String, InventoryState> e : inventory.entrySet()) {
            InventoryState s = e.getValue();
            invSnap.put(e.getKey(), new InventorySnapshot(
                    s.getProductId(),
                    s.getOpeningStock(),
                    s.getOnHand(),
                    s.getReserved(),
                    s.getAvailable(),
                    onOrderByProduct.getOrDefault(e.getKey(), 0),
                    s.getGoodUnitsReceived(),
                    s.getDefectiveUnitsRejected(),
                    s.getUnitsLoadedOut()
            ));
        }

        Map<String, OrderSnapshot> orderSnap = new TreeMap<>();
        for (Map.Entry<String, Order> e : orders.entrySet()) {
            Order o = e.getValue();
            orderSnap.put(e.getKey(), new OrderSnapshot(
                    o.getId(),
                    o.getProductId(),
                    o.getDestinationId(),
                    o.getQuantity(),
                    o.getPrice(),
                    o.getPenalty(),
                    o.getOfferedTick(),
                    o.getOfferExpiryTick(),
                    o.getDeadlineTick(),
                    o.getTransitTicks(),
                    o.getStatus(),
                    o.isLate(),
                    o.getDeliveredTick(),
                    o.getInvoicedTick(),
                    o.getInvoiceDueTick(),
                    o.getPaidTick(),
                    o.getPaidAmount(),
                    o.getStateHistory()
            ));
        }

        Map<String, PurchaseOrderSnapshot> poSnap = new TreeMap<>();
        for (Map.Entry<String, PurchaseOrder> e : purchaseOrders.entrySet()) {
            PurchaseOrder po = e.getValue();
            poSnap.put(e.getKey(), new PurchaseOrderSnapshot(
                    po.getId(),
                    po.getSupplierId(),
                    po.getProductId(),
                    po.getQuantity(),
                    po.getUnitPrice(),
                    po.getTotalCost(),
                    po.getPlacedTick(),
                    po.getDueTick(),
                    po.isTriggeredByReorder(),
                    po.getStatus(),
                    po.getReceivedTick(),
                    po.getGoodUnitsReceived(),
                    po.getDefectiveUnits(),
                    po.getRefundAmount()
            ));
        }

        Map<String, ReorderRuleSnapshot> ruleSnap = new TreeMap<>();
        for (Map.Entry<String, ReorderRule> e : reorderRules.entrySet()) {
            ReorderRule r = e.getValue();
            ruleSnap.put(e.getKey(), new ReorderRuleSnapshot(
                    r.productId(), r.supplierId(), r.reorderPoint(), r.orderQuantity()
            ));
        }

        List<LedgerEntrySnapshot> ledgerSnap = new ArrayList<>(ledger.size());
        for (LedgerEntry entry : ledger) {
            ledgerSnap.add(new LedgerEntrySnapshot(
                    entry.id(), entry.tick(), entry.type(), entry.amount(), entry.reference()
            ));
        }

        return new Snapshot(
                clock.tick(),
                clock.day(),
                clock.hourOfDay(),
                rng.getState(),
                openingCash,
                cash,
                stateHash(),
                Collections.unmodifiableMap(invSnap),
                Collections.unmodifiableMap(orderSnap),
                Collections.unmodifiableMap(poSnap),
                Collections.unmodifiableMap(ruleSnap),
                Collections.unmodifiableList(ledgerSnap)
        );
    }

    /**
     * Computes a deterministic 64-bit hash over the complete simulation world state.
     */
    public long stateHash() {
        StateHasher h = new StateHasher();
        h.addLong(clock.tick());
        h.addLong(rng.getState());
        h.addLong(openingCash);
        h.addLong(cash);
        h.addLong(nextOrderSeq);
        h.addLong(nextPoSeq);
        h.addLong(nextLedgerSeq);

        h.addInt(inventory.size());
        for (InventoryState s : inventory.values()) {
            h.addString(s.getProductId());
            h.addInt(s.getOpeningStock());
            h.addInt(s.getOnHand());
            h.addInt(s.getReserved());
            h.addInt(s.getGoodUnitsReceived());
            h.addInt(s.getDefectiveUnitsRejected());
            h.addInt(s.getUnitsLoadedOut());
            h.addInt(onOrderByProduct.getOrDefault(s.getProductId(), 0));
        }

        h.addInt(reorderRules.size());
        for (ReorderRule r : reorderRules.values()) {
            h.addString(r.productId());
            h.addString(r.supplierId());
            h.addInt(r.reorderPoint());
            h.addInt(r.orderQuantity());
        }

        h.addInt(purchaseOrders.size());
        for (PurchaseOrder po : purchaseOrders.values()) {
            h.addString(po.getId());
            h.addString(po.getSupplierId());
            h.addString(po.getProductId());
            h.addInt(po.getQuantity());
            h.addLong(po.getUnitPrice());
            h.addLong(po.getTotalCost());
            h.addLong(po.getPlacedTick());
            h.addLong(po.getDueTick());
            h.addBoolean(po.isTriggeredByReorder());
            h.addInt(po.getStatus().ordinal());
            h.addLong(po.getReceivedTick());
            h.addInt(po.getGoodUnitsReceived());
            h.addInt(po.getDefectiveUnits());
            h.addLong(po.getRefundAmount());
        }

        h.addInt(orders.size());
        for (Order o : orders.values()) {
            h.addString(o.getId());
            h.addString(o.getProductId());
            h.addString(o.getDestinationId());
            h.addInt(o.getQuantity());
            h.addLong(o.getPrice());
            h.addLong(o.getPenalty());
            h.addLong(o.getOfferedTick());
            h.addLong(o.getOfferExpiryTick());
            h.addLong(o.getDeadlineTick());
            h.addInt(o.getTransitTicks());
            h.addInt(o.getStatus().ordinal());
            h.addBoolean(o.isLate());
            h.addLong(o.getNextTransitionTick());
            h.addLong(o.getDeliveredTick());
            h.addLong(o.getInvoicedTick());
            h.addLong(o.getInvoiceDueTick());
            h.addLong(o.getPaidTick());
            h.addLong(o.getPaidAmount());
        }

        h.addInt(ledger.size());
        for (LedgerEntry entry : ledger) {
            h.addLong(entry.id());
            h.addLong(entry.tick());
            h.addInt(entry.type().ordinal());
            h.addLong(entry.amount());
            h.addString(entry.reference());
        }

        return h.finish();
    }

    /**
     * Fast per-tick invariant check suitable for long multi-seed soak tests (T23).
     * Throws {@link IllegalStateException} immediately on any invariant violation.
     */
    public void assertCoreInvariants() {
        if (cash != openingCash + ledgerSum) {
            throw new IllegalStateException("Cash mismatch at tick " + clock.tick()
                    + ": cash=" + cash + " opening+ledger=" + (openingCash + ledgerSum));
        }

        Map<String, Integer> expectedReserved = new TreeMap<>();
        for (String productId : productIds) {
            expectedReserved.put(productId, 0);
        }

        for (String orderId : activeOrderIds) {
            Order o = orders.get(orderId);
            if (o.getStatus().reservesStock()) {
                expectedReserved.merge(o.getProductId(), o.getQuantity(), Integer::sum);
            }
        }

        for (String productId : productIds) {
            InventoryState s = inventory.get(productId);
            if (s.getReserved() < 0 || s.getReserved() > s.getOnHand()) {
                throw new IllegalStateException("Invalid reserved bounds for " + productId
                        + ": reserved=" + s.getReserved() + ", onHand=" + s.getOnHand());
            }
            if ((long) s.getOpeningStock() + s.getGoodUnitsReceived()
                    != (long) s.getOnHand() + s.getUnitsLoadedOut()) {
                throw new IllegalStateException("Stock conservation broken for " + productId);
            }
            int expected = expectedReserved.getOrDefault(productId, 0);
            if (s.getReserved() != expected) {
                throw new IllegalStateException("Reserved stock mismatch for " + productId
                        + ": state=" + s.getReserved() + ", orders=" + expected);
            }
        }
    }

    /**
     * Fast read-only accessors for bots/UI without allocating a full snapshot copy.
     */
    public List<String> getActiveOrderIds() {
        return List.copyOf(activeOrderIds);
    }

    public OrderStatus getOrderStatus(String orderId) {
        Order o = orders.get(orderId);
        return o == null ? null : o.getStatus();
    }

    public int getAvailableStock(String productId) {
        InventoryState s = inventory.get(productId);
        return s == null ? 0 : s.getAvailable();
    }

    public int getOnOrderStock(String productId) {
        return onOrderByProduct.getOrDefault(productId, 0);
    }

    public int getOrderQuantity(String orderId) {
        Order o = orders.get(orderId);
        return o == null ? 0 : o.getQuantity();
    }

    public String getOrderProductId(String orderId) {
        Order o = orders.get(orderId);
        return o == null ? null : o.getProductId();
    }

    // --- Command handlers ---

    private CommandResult handleAcceptOrder(AcceptOrderCommand cmd) {
        if (cmd.orderId() == null || cmd.orderId().isBlank()) {
            return CommandResult.reject("Order ID must not be blank");
        }
        Order order = orders.get(cmd.orderId());
        if (order == null) {
            return CommandResult.reject("Order not found: " + cmd.orderId());
        }
        if (order.getStatus() != OrderStatus.OFFERED) {
            return CommandResult.reject("Order is not OFFERED: " + order.getStatus());
        }
        if (clock.tick() > order.getOfferExpiryTick()) {
            return CommandResult.reject("Offer has expired at tick " + order.getOfferExpiryTick());
        }
        transitionOrder(order, OrderStatus.ACCEPTED, clock.tick(), pendingCommandEvents);
        return CommandResult.accept();
    }

    private CommandResult handleAllocateOrder(AllocateOrderCommand cmd) {
        if (cmd.orderId() == null || cmd.orderId().isBlank()) {
            return CommandResult.reject("Order ID must not be blank");
        }
        Order order = orders.get(cmd.orderId());
        if (order == null) {
            return CommandResult.reject("Order not found: " + cmd.orderId());
        }
        if (order.getStatus() != OrderStatus.ACCEPTED) {
            return CommandResult.reject("Order is not ACCEPTED: " + order.getStatus());
        }
        InventoryState inv = inventory.get(order.getProductId());
        if (!inv.canReserve(order.getQuantity())) {
            return CommandResult.reject("Insufficient available stock for " + order.getProductId()
                    + " (need=" + order.getQuantity() + ", available=" + inv.getAvailable() + ")");
        }
        inv.reserve(order.getQuantity());
        order.setNextTransitionTick(clock.tick() + config.getPickDurationTicks());
        transitionOrder(order, OrderStatus.ALLOCATED, clock.tick(), pendingCommandEvents);
        return CommandResult.accept();
    }

    private CommandResult handleCancelOrder(CancelOrderCommand cmd) {
        if (cmd.orderId() == null || cmd.orderId().isBlank()) {
            return CommandResult.reject("Order ID must not be blank");
        }
        Order order = orders.get(cmd.orderId());
        if (order == null) {
            return CommandResult.reject("Order not found: " + cmd.orderId());
        }
        if (!order.getStatus().canCancel()) {
            return CommandResult.reject("Order cannot be cancelled in state " + order.getStatus());
        }
        int released = 0;
        if (order.getStatus().reservesStock()) {
            InventoryState inv = inventory.get(order.getProductId());
            inv.release(order.getQuantity());
            released = order.getQuantity();
        }
        long penalty = order.getPenalty();
        recordLedger(clock.tick(), LedgerEntryType.CANCEL_PENALTY, -penalty, order.getId());
        transitionOrder(order, OrderStatus.CANCELLED, clock.tick(), pendingCommandEvents);
        activeOrderIds.remove(order.getId());
        pendingCommandEvents.add(new OrderCancelledEvent(clock.tick(), order.getId(), released, penalty));
        return CommandResult.accept();
    }

    private CommandResult handlePlacePurchaseOrder(PlacePurchaseOrderCommand cmd) {
        if (cmd.supplierId() == null || cmd.supplierId().isBlank()) {
            return CommandResult.reject("Supplier ID must not be blank");
        }
        if (cmd.quantity() <= 0) {
            return CommandResult.reject("Purchase quantity must be positive");
        }
        Supplier supplier = config.getSuppliers().get(cmd.supplierId());
        if (supplier == null) {
            return CommandResult.reject("Supplier not found: " + cmd.supplierId());
        }
        long unitPrice = supplier.unitPriceFor(cmd.quantity());
        long totalCost;
        try {
            totalCost = Math.multiplyExact((long) cmd.quantity(), unitPrice);
        } catch (ArithmeticException ex) {
            return CommandResult.reject("Purchase cost overflow");
        }
        if (cash < totalCost) {
            return CommandResult.reject("Insufficient cash (need=" + totalCost + ", cash=" + cash + ")");
        }
        createPurchaseOrder(supplier, cmd.quantity(), unitPrice, totalCost, clock.tick(), false, pendingCommandEvents);
        return CommandResult.accept();
    }

    private CommandResult handleSetReorderRule(SetReorderRuleCommand cmd) {
        if (cmd.productId() == null || !config.getProducts().containsKey(cmd.productId())) {
            return CommandResult.reject("Unknown product: " + cmd.productId());
        }
        if (cmd.supplierId() == null || !config.getSuppliers().containsKey(cmd.supplierId())) {
            return CommandResult.reject("Unknown supplier: " + cmd.supplierId());
        }
        Supplier supplier = config.getSuppliers().get(cmd.supplierId());
        if (!supplier.productId().equals(cmd.productId())) {
            return CommandResult.reject("Supplier " + cmd.supplierId() + " does not supply " + cmd.productId());
        }
        if (cmd.reorderPoint() < 0) {
            return CommandResult.reject("Reorder point cannot be negative");
        }
        if (cmd.orderQuantity() <= 0) {
            return CommandResult.reject("Order quantity must be positive");
        }
        reorderRules.put(cmd.productId(), new ReorderRule(
                cmd.productId(), cmd.supplierId(), cmd.reorderPoint(), cmd.orderQuantity()
        ));
        return CommandResult.accept();
    }

    private CommandResult handleRemoveReorderRule(RemoveReorderRuleCommand cmd) {
        if (cmd.productId() == null || cmd.productId().isBlank()) {
            return CommandResult.reject("Product ID must not be blank");
        }
        if (reorderRules.remove(cmd.productId()) == null) {
            return CommandResult.reject("No reorder rule for product: " + cmd.productId());
        }
        return CommandResult.accept();
    }

    // --- Tick phases ---

    private void receiveDuePurchaseOrders(long now, List<Event> events) {
        List<String> receivedIds = new ArrayList<>();
        for (String poId : openPoIds) {
            PurchaseOrder po = purchaseOrders.get(poId);
            if (po.getDueTick() > now) {
                continue;
            }
            Supplier supplier = config.getSuppliers().get(po.getSupplierId());
            int defectBps = rng.nextIntInclusive(supplier.minDefectRateBps(), supplier.maxDefectRateBps());
            int defective = (int) (((long) po.getQuantity() * defectBps) / 10_000L);
            if (defective > po.getQuantity()) {
                defective = po.getQuantity();
            }
            int good = po.getQuantity() - defective;
            long refund = (long) defective * po.getUnitPrice();

            InventoryState inv = inventory.get(po.getProductId());
            inv.receive(good, defective);
            onOrderByProduct.merge(po.getProductId(), -po.getQuantity(), Integer::sum);

            if (refund > 0) {
                recordLedger(now, LedgerEntryType.DEFECT_REFUND, refund, po.getId());
            }
            po.markReceived(now, good, defective, refund);
            receivedIds.add(poId);

            events.add(new PurchaseOrderReceivedEvent(
                    now, po.getId(), po.getProductId(), good, defective, refund
            ));
        }
        for (String poId : receivedIds) {
            openPoIds.remove(poId);
        }
    }

    private void progressOrders(long now, List<Event> events) {
        for (String orderId : activeOrderIds) {
            Order order = orders.get(orderId);
            switch (order.getStatus()) {
                case ALLOCATED -> {
                    if (now >= order.getNextTransitionTick()) {
                        transitionOrder(order, OrderStatus.PICKED, now, events);
                        order.setNextTransitionTick(now + config.getLoadDurationTicks());
                    }
                }
                case PICKED -> {
                    if (now >= order.getNextTransitionTick()) {
                        InventoryState inv = inventory.get(order.getProductId());
                        inv.loadOut(order.getQuantity());
                        transitionOrder(order, OrderStatus.LOADED, now, events);
                        order.setNextTransitionTick(now + config.getDispatchDelayTicks());
                    }
                }
                case LOADED -> {
                    if (now >= order.getNextTransitionTick()) {
                        transitionOrder(order, OrderStatus.IN_TRANSIT, now, events);
                        order.setNextTransitionTick(now + order.getTransitTicks());
                    }
                }
                case IN_TRANSIT -> {
                    if (now >= order.getNextTransitionTick()) {
                        order.setDeliveredTick(now);
                        if (now > order.getDeadlineTick() && !order.isLate()) {
                            order.markLate();
                            events.add(new OrderLateFlaggedEvent(now, order.getId(), order.getDeadlineTick()));
                        }
                        transitionOrder(order, OrderStatus.DELIVERED, now, events);
                        order.setNextTransitionTick(now + 1);
                    }
                }
                case DELIVERED -> {
                    if (now >= order.getNextTransitionTick()) {
                        order.setInvoicedTick(now);
                        order.setInvoiceDueTick(now + config.getInvoicePaymentTermTicks());
                        transitionOrder(order, OrderStatus.INVOICED, now, events);
                    }
                }
                default -> {
                    // Other states progress via commands, settlement, or expiry.
                }
            }
        }
    }

    private void settleDueInvoices(long now, List<Event> events) {
        List<String> paidIds = new ArrayList<>();
        for (String orderId : activeOrderIds) {
            Order order = orders.get(orderId);
            if (order.getStatus() == OrderStatus.INVOICED && order.getInvoiceDueTick() <= now) {
                long payout = order.computeInvoicePayout();
                order.setPaidTick(now);
                order.setPaidAmount(payout);
                recordLedger(now, LedgerEntryType.INVOICE_PAYMENT, payout, order.getId());
                transitionOrder(order, OrderStatus.PAID, now, events);
                paidIds.add(orderId);
                events.add(new InvoicePaidEvent(now, order.getId(), payout, order.isLate()));
            }
        }
        for (String orderId : paidIds) {
            activeOrderIds.remove(orderId);
        }
    }

    private void expireOffersAndFlagLateOrders(long now, List<Event> events) {
        List<String> expiredIds = new ArrayList<>();
        for (String orderId : activeOrderIds) {
            Order order = orders.get(orderId);
            if (order.getStatus() == OrderStatus.OFFERED && now > order.getOfferExpiryTick()) {
                transitionOrder(order, OrderStatus.EXPIRED, now, events);
                expiredIds.add(orderId);
                events.add(new OrderExpiredEvent(now, order.getId()));
            } else if (order.getStatus().canFlagLate() && !order.isLate() && now > order.getDeadlineTick()) {
                order.markLate();
                events.add(new OrderLateFlaggedEvent(now, order.getId(), order.getDeadlineTick()));
            }
        }
        for (String orderId : expiredIds) {
            activeOrderIds.remove(orderId);
        }
    }

    private void chargeHoldingCosts(long now, long day, List<Event> events) {
        for (String productId : productIds) {
            InventoryState inv = inventory.get(productId);
            Product product = config.getProducts().get(productId);
            if (inv.getOnHand() > 0 && product.holdingCostPerUnitPerDay() > 0) {
                long cost = Math.multiplyExact((long) inv.getOnHand(), product.holdingCostPerUnitPerDay());
                recordLedger(now, LedgerEntryType.HOLDING_COST, -cost, productId + "@day" + day);
                events.add(new HoldingCostChargedEvent(now, day, productId, inv.getOnHand(), cost));
            }
        }
    }

    private void applyReorderRules(long now, List<Event> events) {
        for (Map.Entry<String, ReorderRule> entry : reorderRules.entrySet()) {
            ReorderRule rule = entry.getValue();
            InventoryState inv = inventory.get(rule.productId());
            int available = inv.getAvailable();
            int onOrder = onOrderByProduct.getOrDefault(rule.productId(), 0);
            if ((long) available + onOrder <= rule.reorderPoint()) {
                Supplier supplier = config.getSuppliers().get(rule.supplierId());
                long unitPrice = supplier.unitPriceFor(rule.orderQuantity());
                long totalCost = Math.multiplyExact((long) rule.orderQuantity(), unitPrice);
                if (cash < totalCost) {
                    events.add(new ReorderSkippedEvent(
                            now, rule.productId(), rule.supplierId(),
                            totalCost, cash, "Insufficient cash"
                    ));
                    continue;
                }
                PurchaseOrder po = createPurchaseOrder(
                        supplier, rule.orderQuantity(), unitPrice, totalCost, now, true, events
                );
                events.add(new ReorderTriggeredEvent(
                        now, rule.productId(), po.getId(),
                        available, onOrder, rule.reorderPoint(), rule.orderQuantity()
                ));
            }
        }
    }

    private void generateDailyOffers(long now, List<Event> events) {
        for (int i = 0; i < config.getOffersPerDay(); i++) {
            String productId = productIds.get(rng.nextInt(productIds.size()));
            String destinationId = destinationIds.get(rng.nextInt(destinationIds.size()));
            Destination dest = config.getDestinations().get(destinationId);

            int qty = rng.nextIntInclusive(config.getMinOrderQuantity(), config.getMaxOrderQuantity());
            long refUnitCost = referenceUnitCost(productId);
            long unitMargin = rng.nextLongInclusive(config.getMinUnitMarginMinor(), config.getMaxUnitMarginMinor());
            long price = Math.multiplyExact(refUnitCost + unitMargin, (long) qty);

            int penaltyBps = rng.nextIntInclusive(config.getPenaltyRateMinBps(), config.getPenaltyRateMaxBps());
            long penalty = (price * penaltyBps) / 10_000L;

            int slack = rng.nextIntInclusive(config.getMinDeadlineSlackTicks(), config.getMaxDeadlineSlackTicks());
            long expiryTick = now + config.getOfferExpiryTicks();
            long deadlineTick = now
                    + config.getPickDurationTicks()
                    + config.getLoadDurationTicks()
                    + config.getDispatchDelayTicks()
                    + dest.transitTicks()
                    + slack;

            createOrder(productId, destinationId, qty, price, penalty,
                    expiryTick, deadlineTick, dest.transitTicks(), events);
        }
    }

    // --- Helpers ---

    private long referenceUnitCost(String productId) {
        long best = Long.MAX_VALUE;
        for (Supplier s : config.getSuppliers().values()) {
            if (s.productId().equals(productId) && s.baseUnitPrice() < best) {
                best = s.baseUnitPrice();
            }
        }
        return best == Long.MAX_VALUE ? 100L : best;
    }

    private String createOrder(
            String productId,
            String destinationId,
            int quantity,
            long price,
            long penalty,
            long offerExpiryTick,
            long deadlineTick,
            int transitTicks,
            List<Event> events
    ) {
        String id = String.format("ORD-%06d", nextOrderSeq++);
        Order order = new Order(
                id, productId, destinationId, quantity, price, penalty,
                clock.tick(), offerExpiryTick, deadlineTick, transitTicks
        );
        orders.put(id, order);
        activeOrderIds.add(id);
        events.add(new OrderOfferedEvent(
                clock.tick(), id, productId, destinationId, quantity, price, penalty,
                offerExpiryTick, deadlineTick
        ));
        return id;
    }

    private PurchaseOrder createPurchaseOrder(
            Supplier supplier,
            int quantity,
            long unitPrice,
            long totalCost,
            long placedTick,
            boolean triggeredByReorder,
            List<Event> events
    ) {
        int leadTime = rng.nextIntInclusive(supplier.minLeadTimeTicks(), supplier.maxLeadTimeTicks());
        String id = String.format("PO-%06d", nextPoSeq++);
        PurchaseOrder po = new PurchaseOrder(
                id, supplier.id(), supplier.productId(), quantity, unitPrice,
                placedTick, placedTick + leadTime, triggeredByReorder
        );
        purchaseOrders.put(id, po);
        openPoIds.add(id);
        onOrderByProduct.merge(supplier.productId(), quantity, Integer::sum);
        recordLedger(placedTick, LedgerEntryType.PURCHASE_ORDER, -totalCost, id);
        events.add(new PurchaseOrderPlacedEvent(
                placedTick, id, supplier.id(), supplier.productId(), quantity,
                unitPrice, totalCost, po.getDueTick(), triggeredByReorder
        ));
        return po;
    }

    private void transitionOrder(Order order, OrderStatus next, long tick, List<Event> events) {
        OrderStatus prev = order.getStatus();
        order.transitionTo(next);
        events.add(new OrderStateChangedEvent(tick, order.getId(), prev, next));
    }

    private void recordLedger(long tick, LedgerEntryType type, long amount, String reference) {
        long id = nextLedgerSeq++;
        ledger.add(new LedgerEntry(id, tick, type, amount, reference));
        ledgerSum = Math.addExact(ledgerSum, amount);
        cash = Math.addExact(cash, amount);
    }
}
