package org.privatebloodglucosemeter.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/** One stored result, as sent by the meter. The value is kept in the meter's own unit. */
public final class Reading {
    /** mg/dL per mmol/L (glucose molar mass 180.156 g/mol). */
    static final BigDecimal MGDL_PER_MMOL = new BigDecimal("18.0156");

    public static final int STATUS_HIGH = 1 << 5;
    public static final int STATUS_LOW = 1 << 6;
    /** Bits that say the result itself may be bad: sensor, sample, strip, temperature or device fault. */
    private static final int STATUS_FAULTS = 0x079E;
    private static final int STATUS_TIME_FAULT = 1 << 11;
    private static final int TYPE_CONTROL = 10;

    /**
     * True chronological order, newest first. Base time is used because, unlike the displayed time,
     * it does not move when the user changes the meter's clock. Undated readings go last.
     */
    public static final Comparator<Reading> NEWEST_FIRST =
        Comparator.comparing((Reading r) -> r.baseTime, Comparator.nullsFirst(Comparator.<LocalDateTime>naturalOrder()))
            .thenComparingInt(r -> r.sequence).reversed();

    public int sequence;
    /** Null when the meter did not send a valid date. */
    public LocalDateTime baseTime;
    public int offsetMinutes;
    /** Null when the meter sent no usable number. */
    public BigDecimal value;
    /** True for mmol/L, false for mg/dL. */
    public boolean mmol;
    public int type;
    public int status;
    public int meal;

    /** The time the meter displays: base time plus the user's clock adjustment. */
    public LocalDateTime time() { return baseTime == null ? null : baseTime.plusMinutes(offsetMinutes); }

    /** Text form of the base time for storage; empty when undated. */
    public String baseKey() { return baseTime == null ? "" : baseTime.toString(); }

    /** The newest real glucose result, or null. Skips control tests, faulty results and undated readings. */
    public static Reading latest(List<Reading> newestFirst) {
        for (Reading r : newestFirst) {
            boolean result = r.value != null || r.isHigh() || r.isLow();
            if (result && r.baseTime != null && !r.isControl() && !r.hasFault()) return r;
        }
        return null;
    }

    public boolean isControl() { return type == TYPE_CONTROL; }
    public boolean isHigh() { return (status & STATUS_HIGH) != 0; }
    public boolean isLow() { return (status & STATUS_LOW) != 0; }
    public boolean hasFault() { return (status & STATUS_FAULTS) != 0; }
    public boolean hasTimeFault() { return (status & STATUS_TIME_FAULT) != 0; }

    /** Only ordinary, in-range results belong on a graph. */
    public boolean isPlottable() {
        return value != null && baseTime != null && !isControl() && !isHigh() && !isLow() && !hasFault();
    }

    public BigDecimal in(boolean wantMmol) {
        if (value == null) return null;
        BigDecimal v = value;
        if (wantMmol && !mmol) v = value.divide(MGDL_PER_MMOL, 6, RoundingMode.HALF_UP);
        if (!wantMmol && mmol) v = value.multiply(MGDL_PER_MMOL);
        return v.setScale(wantMmol ? 1 : 0, RoundingMode.HALF_UP);
    }

    public String text(boolean wantMmol) {
        if (isHigh()) return "HI";
        if (isLow()) return "LO";
        return value == null ? "--" : in(wantMmol).toPlainString();
    }

    public static String unit(boolean mmol) { return mmol ? "mmol/L" : "mg/dL"; }

    public String mealText() {
        switch (meal) {
            case 1: return "Before meal";
            case 2: return "After meal";
            case 3: return "Fasting";
            case 4: return "Casual";
            case 5: return "Bedtime";
            default: return "";
        }
    }

    public String notes() {
        StringBuilder s = new StringBuilder(mealText());
        if (baseTime == null) add(s, "Date unknown");
        if (isControl()) add(s, "Control solution");
        if (hasFault()) add(s, "Meter reported a fault");
        if (hasTimeFault()) add(s, "Meter clock fault");
        return s.toString();
    }

    private static void add(StringBuilder s, String t) {
        if (s.length() > 0) s.append(", ");
        s.append(t);
    }
}
