package org.privatebloodglucosemeter.core;

/** How many plottable readings fall in each zone, for a time-in-range summary. */
public final class ZoneStats {
    public final int low, inRange, high;

    public ZoneStats(int low, int inRange, int high) {
        this.low = low;
        this.inRange = inRange;
        this.high = high;
    }

    public int total() { return low + inRange + high; }

    /** Percentage in a zone, 0 when there are no readings. */
    public int percent(Zone z) {
        int t = total();
        if (t == 0) return 0;
        int n = z == Zone.LOW ? low : z == Zone.HIGH ? high : inRange;
        return Math.round(n * 100f / t);
    }

    /** Counts only ordinary, in-range-countable readings (same ones the graph plots). */
    public static ZoneStats of(Iterable<Reading> readings, int lowMgdl, int highMgdl) {
        int lo = 0, in = 0, hi = 0;
        for (Reading r : readings) {
            if (!r.isPlottable()) continue;
            switch (Zone.of(r.in(false), lowMgdl, highMgdl)) {
                case LOW: lo++; break;
                case HIGH: hi++; break;
                default: in++;
            }
        }
        return new ZoneStats(lo, in, hi);
    }
}
