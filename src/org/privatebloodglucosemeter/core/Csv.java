package org.privatebloodglucosemeter.core;

import java.time.format.DateTimeFormatter;
import java.util.List;

public final class Csv {
    private Csv() {}
    private static final DateTimeFormatter T = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Values are exported in the unit the meter sent, never converted. */
    public static String export(List<Reading> readings) {
        StringBuilder s = new StringBuilder("meter_time,value,unit,notes,sequence,status_bits\r\n");
        for (Reading r : readings) {
            s.append(r.time() == null ? "" : T.format(r.time())).append(',').append(r.text(r.mmol)).append(',')
             .append(Reading.unit(r.mmol)).append(",\"").append(r.notes()).append("\",")
             .append(r.sequence).append(',').append(r.status).append("\r\n");
        }
        return s.toString();
    }
}
