package com.logixprime.sim.formula;

/**
 * Pure inventory planning formulas from the Phase 1 specification.
 * All quantity results (EOQ, safety stock, reorder point) are rounded up.
 */
public final class InventoryFormulas {
    private static final double ROUNDING_EPS = 1e-9;

    private InventoryFormulas() {
    }

    /**
     * Economic Order Quantity: {@code ceil(sqrt(2 * D * S / H))}.
     *
     * @param annualDemand   annual demand {@code D} (> 0)
     * @param orderCost      cost per order {@code S} (> 0)
     * @param annualHoldCost annual holding cost per unit {@code H} (> 0)
     */
    public static int eoq(double annualDemand, double orderCost, double annualHoldCost) {
        if (annualDemand <= 0 || orderCost <= 0 || annualHoldCost <= 0) {
            throw new IllegalArgumentException("D, S, and H must all be positive");
        }
        double raw = Math.sqrt((2.0 * annualDemand * orderCost) / annualHoldCost);
        return ceilPositive(raw);
    }

    /**
     * Safety Stock: {@code ceil(z * sigmaD * sqrt(leadTimeDays))}.
     *
     * @param zServiceFactor     service-level z score (>= 0)
     * @param dailyDemandStdDev  standard deviation of daily demand (>= 0)
     * @param leadTimeDays       lead time in days (>= 0)
     */
    public static int safetyStock(double zServiceFactor, double dailyDemandStdDev, double leadTimeDays) {
        if (zServiceFactor < 0 || dailyDemandStdDev < 0 || leadTimeDays < 0) {
            throw new IllegalArgumentException("z, sigmaD, and leadTimeDays cannot be negative");
        }
        double raw = zServiceFactor * dailyDemandStdDev * Math.sqrt(leadTimeDays);
        return ceilNonNegative(raw);
    }

    /**
     * Reorder Point: {@code ceil(avgDailyDemand * leadTimeDays + safetyStock)}.
     */
    public static int reorderPoint(
            double avgDailyDemand,
            double leadTimeDays,
            double zServiceFactor,
            double dailyDemandStdDev
    ) {
        if (avgDailyDemand < 0 || leadTimeDays < 0) {
            throw new IllegalArgumentException("avgDailyDemand and leadTimeDays cannot be negative");
        }
        int ss = safetyStock(zServiceFactor, dailyDemandStdDev, leadTimeDays);
        double raw = (avgDailyDemand * leadTimeDays) + ss;
        return ceilNonNegative(raw);
    }

    /**
     * On-Time In-Full ratio in {@code [0.0, 1.0]}. Returns {@code 1.0} if totalDelivered is 0.
     */
    public static double otif(int onTimeInFull, int totalDelivered) {
        if (totalDelivered < 0 || onTimeInFull < 0 || onTimeInFull > totalDelivered) {
            throw new IllegalArgumentException("Invalid OTIF counts");
        }
        if (totalDelivered == 0) {
            return 1.0;
        }
        return (double) onTimeInFull / totalDelivered;
    }

    private static int ceilPositive(double value) {
        return Math.max(1, ceilNonNegative(value));
    }

    private static int ceilNonNegative(double value) {
        if (value <= 0.0) {
            return 0;
        }
        return (int) Math.ceil(value - ROUNDING_EPS);
    }
}
