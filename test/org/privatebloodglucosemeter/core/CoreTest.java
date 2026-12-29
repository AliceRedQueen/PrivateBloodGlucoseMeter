package org.privatebloodglucosemeter.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Plain main() tests, so the project needs no test library. */
public final class CoreTest {
    static int n;
    static void eq(String what, Object want, Object got) {
        n++;
        if (!String.valueOf(want).equals(String.valueOf(got)))
            throw new AssertionError(what + ": wanted " + want + ", got " + got);
    }
    static byte[] hex(String s) {
        String[] p = s.trim().split("\\s+");
        byte[] b = new byte[p.length];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(p[i], 16);
        return b;
    }
    static void rejects(String what, String msg) {
        n++;
        try { GlucoseProtocol.measurement(hex(msg)); }
        catch (IllegalArgumentException e) { return; }
        throw new AssertionError(what + " was accepted");
    }

    static List<Reading> sorted(Reading... r) {
        List<Reading> l = new ArrayList<>(Arrays.asList(r));
        l.sort(Reading.NEWEST_FIRST);
        return l;
    }

    static void ordering() {
        // Taken with the clock 7 days fast; "newer" was taken a day later, after the clock was corrected.
        Reading fast = GlucoseProtocol.measurement(hex("03 01 00 EA 07 0C 14 0A 00 00 60 27 FA B0 11"));
        Reading newer = GlucoseProtocol.measurement(hex("02 02 00 EA 07 0C 15 0A 00 00 3C B0 11"));
        Reading control = GlucoseProtocol.measurement(hex("02 03 00 EA 07 0C 16 0A 00 00 78 B0 1A"));
        Reading faulty = GlucoseProtocol.measurement(hex("0A 04 00 EA 07 0C 17 0A 00 00 78 B0 11 80 00"));
        Reading undated = GlucoseProtocol.measurement(hex("02 05 00 00 00 00 00 0A 00 00 78 B0 11"));
        Reading low = GlucoseProtocol.measurement(hex("0A 06 00 EA 07 0C 18 0A 00 00 14 B0 11 40 00"));

        eq("clock change keeps true order", "60", Reading.latest(sorted(fast, newer)).text(false));
        eq("control, faulty and undated are not latest", "60",
            Reading.latest(sorted(undated, control, faulty, newer, fast)).text(false));
        eq("LO can be latest", "LO", Reading.latest(sorted(newer, low)).text(false));
        eq("nothing to show", null, Reading.latest(sorted(control, undated)));

        eq("undated keeps its value", "120", undated.text(false));
        eq("undated note", "Date unknown", undated.notes());
        eq("undated not plotted", false, undated.isPlottable());
        eq("undated sorts last", 5, sorted(undated, newer, fast).get(2).sequence);
        eq("undated csv", ",120,mg/dL,\"Date unknown\",5,0", Csv.export(Arrays.asList(undated)).split("\r\n")[1]);
        eq("impossible date is undated", null,
            GlucoseProtocol.measurement(hex("02 07 00 EA 07 0D 14 0A 00 00 78 B0 11")).time());
        Reading first = GlucoseProtocol.measurement(hex("02 01 00 EA 07 0C 15 0A 00 00 3C B0 11"));
        eq("same second falls back to sequence", 2, sorted(first, newer).get(0).sequence);
    }

    public static void main(String[] a) {
        ordering();
        // seq 258, 2026-12-23 21:30:05, 120 mg/dL (120e-5 kg/L), capillary whole blood
        String t = "EA 07 0C 17 15 1E 05 ";
        Reading r = GlucoseProtocol.measurement(hex("02 02 01 " + t + "78 B0 11"));
        eq("sequence", 258, r.sequence);
        eq("time", "2026-12-23T21:30:05", r.time());
        eq("mg/dL", "120", r.text(false));
        eq("converted", "6.7", r.text(true));
        eq("plottable", true, r.isPlottable());

        r = GlucoseProtocol.measurement(hex("07 01 00 " + t + "C4 FF 43 C0 11"));
        eq("offset -60 min", "2026-12-23T20:30:05", r.time());
        eq("mmol/L", "6.7", r.text(true));
        eq("mmol to mg/dL", "121", r.text(false));

        r = GlucoseProtocol.measurement(hex("03 01 00 " + t + "3C 00 78 B0 11"));
        eq("offset +60 min", "2026-12-23T22:30:05", r.time());
        r = GlucoseProtocol.measurement(hex("03 01 00 " + t + "B4 00 78 B0 11"));
        eq("offset crosses midnight", "2026-12-24T00:30:05", r.time());

        r = GlucoseProtocol.measurement(hex("0A 01 00 " + t + "FF 07 11 20 00"));
        eq("high flag", "HI", r.text(false));
        eq("high not plotted", false, r.isPlottable());
        r = GlucoseProtocol.measurement(hex("0A 01 00 " + t + "14 B0 11 40 00"));
        eq("low flag beats number", "LO", r.text(false));
        eq("+INF", "HI", GlucoseProtocol.measurement(hex("02 01 00 " + t + "FE 07 11")).text(false));
        eq("-INF", "LO", GlucoseProtocol.measurement(hex("02 01 00 " + t + "02 08 11")).text(false));
        eq("NaN", "--", GlucoseProtocol.measurement(hex("02 01 00 " + t + "FF 07 11")).text(false));
        eq("no value sent", "--", GlucoseProtocol.measurement(hex("00 01 00 " + t)).text(false));

        r = GlucoseProtocol.measurement(hex("02 01 00 " + t + "78 B0 1A"));
        eq("control solution", "Control solution", r.notes());
        eq("control not plotted", false, r.isPlottable());
        r = GlucoseProtocol.measurement(hex("0A 01 00 " + t + "78 B0 11 80 00"));
        eq("fault not plotted", false, r.isPlottable());
        r = GlucoseProtocol.measurement(hex("0A 01 00 " + t + "78 B0 11 01 00"));
        eq("low battery is not a bad result", true, r.isPlottable());

        rejects("truncated value", "02 01 00 " + t + "78");

        eq("negative sfloat", "-1.5", GlucoseProtocol.sfloat(0xFFF1));
        eq("meal", "[5, 1]", Arrays.toString(GlucoseProtocol.context(hex("02 05 00 01"))));
        eq("meal after extended flags and carbs", "[5, 3]",
            Arrays.toString(GlucoseProtocol.context(hex("83 05 00 00 01 0A B0 03"))));
        eq("no meal", "[5, 0]", Arrays.toString(GlucoseProtocol.context(hex("00 05 00"))));

        eq("zone below low is red", "LOW", Zone.of(new BigDecimal("69"), 70, 180).toString());
        eq("zone at low is in range", "IN_RANGE", Zone.of(new BigDecimal("70"), 70, 180).toString());
        eq("zone mid is in range", "IN_RANGE", Zone.of(new BigDecimal("120"), 70, 180).toString());
        eq("zone at high is in range", "IN_RANGE", Zone.of(new BigDecimal("180"), 70, 180).toString());
        eq("zone above high is yellow", "HIGH", Zone.of(new BigDecimal("181"), 70, 180).toString());
        eq("zone of no value is in range", "IN_RANGE", Zone.of(null, 70, 180).toString());

        // Time-in-zone over a mix of readings (plus a control and an undated one that must not count).
        Reading zLow = GlucoseProtocol.measurement(hex("02 01 00 " + t + "3C B0 11"));   // 60 mg/dL
        Reading zIn = GlucoseProtocol.measurement(hex("02 02 00 " + t + "78 B0 11"));    // 120 mg/dL
        Reading zIn2 = GlucoseProtocol.measurement(hex("02 03 00 " + t + "96 B0 11"));   // 150 mg/dL
        Reading zHigh = GlucoseProtocol.measurement(hex("02 04 00 " + t + "0A B1 11"));  // 266 mg/dL
        Reading zCtl = GlucoseProtocol.measurement(hex("02 05 00 " + t + "78 B0 1A"));   // control, ignored
        Reading zUndated = GlucoseProtocol.measurement(hex("02 06 00 00 00 00 00 0A 00 00 78 B0 11")); // no date
        ZoneStats zs = ZoneStats.of(Arrays.asList(zLow, zIn, zIn2, zHigh, zCtl, zUndated), 70, 180);
        eq("zone stats total ignores control+undated", 4, zs.total());
        eq("zone stats low", 1, zs.low);
        eq("zone stats in range", 2, zs.inRange);
        eq("zone stats high", 1, zs.high);
        eq("zone stats percent in range", 50, zs.percent(Zone.IN_RANGE));
        eq("zone stats empty percent", 0, new ZoneStats(0, 0, 0).percent(Zone.LOW));

        eq("request all", "[1, 1]", Arrays.toString(GlucoseProtocol.requestAll()));
        eq("request from 300", "[1, 3, 1, 44, 1]", Arrays.toString(GlucoseProtocol.requestFrom(300)));
        eq("result ok", 1, GlucoseProtocol.reportResult(hex("06 00 01 01")));
        eq("result none", 6, GlucoseProtocol.reportResult(hex("06 00 01 06")));
        eq("other message", -1, GlucoseProtocol.reportResult(hex("05 00 01 00")));

        r = GlucoseProtocol.measurement(hex("02 02 01 " + t + "78 B0 11"));
        r.meal = 1;
        eq("csv", "2026-12-23 21:30:05,120,mg/dL,\"Before meal\",258,0",
            Csv.export(Arrays.asList(r)).split("\r\n")[1]);
        System.out.println("PASS: " + n + " checks");
    }
}
