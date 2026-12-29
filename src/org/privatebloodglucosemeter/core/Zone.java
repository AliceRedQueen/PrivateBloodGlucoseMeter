package org.privatebloodglucosemeter.core;

import java.math.BigDecimal;

/**
 * Which colour band a glucose value falls in, by the user's own thresholds (held in mg/dL).
 * The thresholds are the user's choice; the app asserts no clinical target of its own.
 */
public enum Zone {
    LOW, IN_RANGE, HIGH;

    /** Classifies a value given in mg/dL. Both boundaries count as in range. */
    public static Zone of(BigDecimal mgdl, int lowMgdl, int highMgdl) {
        if (mgdl == null) return IN_RANGE;
        double v = mgdl.doubleValue();
        if (v < lowMgdl) return LOW;
        if (v > highMgdl) return HIGH;
        return IN_RANGE;
    }
}
