package org.privatebloodglucosemeter.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.privatebloodglucosemeter.core.Reading;

/** Readings in the app's private storage. */
final class Store extends SQLiteOpenHelper {
    Store(Context c) { super(c, "readings.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        // Sequence plus base time identifies a record even if the meter's counter restarts.
        db.execSQL("CREATE TABLE reading (seq INTEGER NOT NULL, base TEXT NOT NULL, offset INTEGER NOT NULL,"
            + " value TEXT, mmol INTEGER NOT NULL, type INTEGER NOT NULL, status INTEGER NOT NULL,"
            + " meal INTEGER NOT NULL, PRIMARY KEY (seq, base))");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {
        throw new IllegalStateException("No upgrade path from version " + from);
    }

    /** Saves a finished sync in one transaction and returns how many readings were new. */
    long save(Collection<Reading> readings) {
        SQLiteDatabase db = getWritableDatabase();
        long before = DatabaseUtils.queryNumEntries(db, "reading");
        db.beginTransaction();
        try {
            for (Reading r : readings) {
                ContentValues v = new ContentValues();
                v.put("seq", r.sequence);
                v.put("base", r.baseKey());
                v.put("offset", r.offsetMinutes);
                v.put("value", r.value == null ? null : r.value.toPlainString());
                v.put("mmol", r.mmol ? 1 : 0);
                v.put("type", r.type);
                v.put("status", r.status);
                v.put("meal", r.meal);
                db.insertWithOnConflict("reading", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return DatabaseUtils.queryNumEntries(db, "reading") - before;
    }

    /** All readings, newest first. */
    List<Reading> all() {
        List<Reading> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT seq, base, offset, value, mmol, type, status, meal FROM reading", null)) {
            while (c.moveToNext()) {
                Reading r = new Reading();
                r.sequence = c.getInt(0);
                String base = c.getString(1);
                r.baseTime = base.isEmpty() ? null : LocalDateTime.parse(base);
                r.offsetMinutes = c.getInt(2);
                r.value = c.isNull(3) ? null : new BigDecimal(c.getString(3));
                r.mmol = c.getInt(4) != 0;
                r.type = c.getInt(5);
                r.status = c.getInt(6);
                r.meal = c.getInt(7);
                out.add(r);
            }
        }
        out.sort(Reading.NEWEST_FIRST);
        return out;
    }
}
