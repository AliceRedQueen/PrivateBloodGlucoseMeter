package org.privatebloodglucosemeter.core;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;

/** Bluetooth SIG Glucose Service (0x1808) messages. No Android code, so it can be tested on a PC. */
public final class GlucoseProtocol {
    private GlucoseProtocol() {}

    public static final int RESULT_OK = 1;
    public static final int RESULT_NO_RECORDS = 6;

    /** Bounds-checked little-endian reader. */
    private static final class In {
        final byte[] b;
        int p;
        In(byte[] b) { this.b = b; }
        int u8() {
            if (p >= b.length) throw new IllegalArgumentException("Message too short");
            return b[p++] & 0xFF;
        }
        int u16() { int lo = u8(); return lo | u8() << 8; }
        int s16() { return (short) u16(); }
    }

    /** IEEE 11073 16-bit float. Returns null for NaN, infinities and reserved codes. */
    static BigDecimal sfloat(int raw) {
        int m = raw & 0x0FFF;
        if (m >= 0x07FE && m <= 0x0802) return null;
        if (m >= 0x0800) m -= 0x1000;
        int e = raw >> 12;
        if (e >= 8) e -= 16;
        return BigDecimal.valueOf(m).scaleByPowerOfTen(e);
    }

    /** Glucose Measurement, 0x2A18. */
    public static Reading measurement(byte[] data) {
        In in = new In(data);
        int flags = in.u8();
        Reading r = new Reading();
        r.sequence = in.u16();
        int year = in.u16(), month = in.u8(), day = in.u8(), h = in.u8(), min = in.u8(), s = in.u8();
        try {
            r.baseTime = LocalDateTime.of(year, month, day, h, min, s);
        } catch (DateTimeException e) {
            r.baseTime = null; // The standard allows unknown dates. Keep the result, marked as undated.
        }
        if ((flags & 1) != 0) r.offsetMinutes = in.s16();
        int raw = 0;
        boolean hasValue = (flags & 2) != 0;
        if (hasValue) {
            r.mmol = (flags & 4) != 0;
            raw = in.u16();
            BigDecimal v = sfloat(raw);
            // The wire unit is mol/L or kg/L.
            if (v != null) r.value = v.scaleByPowerOfTen(r.mmol ? 3 : 5);
            r.type = in.u8() & 0x0F;
        }
        if ((flags & 8) != 0) r.status = in.u16();
        if (hasValue && (raw & 0x0FFF) == 0x07FE) r.status |= Reading.STATUS_HIGH;
        if (hasValue && (raw & 0x0FFF) == 0x0802) r.status |= Reading.STATUS_LOW;
        return r;
    }

    /** Glucose Measurement Context, 0x2A34. Returns {sequence, meal}; meal is 0 when absent. */
    public static int[] context(byte[] data) {
        In in = new In(data);
        int flags = in.u8();
        int seq = in.u16();
        if ((flags & 0x80) != 0) in.u8();
        if ((flags & 1) != 0) { in.u8(); in.u16(); }
        return new int[] {seq, (flags & 2) != 0 ? in.u8() : 0};
    }

    /** Record Access Control Point: report every stored record. */
    public static byte[] requestAll() { return new byte[] {1, 1}; }

    /** Report records whose sequence number is at least seq. */
    public static byte[] requestFrom(int seq) {
        return new byte[] {1, 3, 1, (byte) seq, (byte) (seq >> 8)};
    }

    /** Result code answering a report request, or -1 if this is some other message. */
    public static int reportResult(byte[] d) {
        return d.length >= 4 && d[0] == 6 && d[2] == 1 ? d[3] & 0xFF : -1;
    }
}
