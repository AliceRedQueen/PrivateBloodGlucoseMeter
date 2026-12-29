package org.privatebloodglucosemeter.app;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothStatusCodes;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.privatebloodglucosemeter.core.GlucoseProtocol;
import org.privatebloodglucosemeter.core.Reading;

/**
 * Downloads stored readings over the standard Glucose Service. Everything runs on the main thread.
 * The only things ever written to the meter are notification switches and "report records" requests.
 */
@SuppressLint("MissingPermission") // MainActivity checks permissions before creating this.
final class MeterClient {
    interface Listener {
        void onProgress(String text);
        void onDone(Collection<Reading> readings);
        void onFailed(String reason);
    }

    static final UUID GLUCOSE = uuid(0x1808);
    private static final UUID MEASUREMENT = uuid(0x2A18), CONTEXT = uuid(0x2A34), RACP = uuid(0x2A52), CCCD = uuid(0x2902);
    private static final long PAIR_TIMEOUT = 90_000, STEP_TIMEOUT = 30_000;
    /** Longer than Android's own limit of about 30 seconds, so its failure arrives first and is retried. */
    private static final long CONNECT_TIMEOUT = 45_000;
    private static final String PAIR_AGAIN =
        " If this repeats, forget the meter in Android's Bluetooth settings and pair again.";

    private final Context context;
    private final BluetoothDevice device;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> fail("The meter stopped responding. Wake it, keep it close and try again.");
    private final Map<Integer, Reading> readings = new LinkedHashMap<>();
    private final Map<Integer, Integer> meals = new LinkedHashMap<>();
    private final ArrayDeque<BluetoothGattCharacteristic> toEnable = new ArrayDeque<>();

    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic racp;
    /** The last record of the previous sync, or -1 to download everything. */
    private int anchorSeq;
    private final String anchorTime;
    private int retries = 2;
    private boolean pairing, finished, linked, subscribed;

    MeterClient(Context context, BluetoothDevice device, int anchorSeq, String anchorTime, Listener listener) {
        this.context = context;
        this.device = device;
        this.anchorSeq = anchorSeq;
        this.anchorTime = anchorTime;
        this.listener = listener;
    }

    private static UUID uuid(int id) {
        return UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", id));
    }

    void start() {
        // Only the system can send this broadcast, so exporting the receiver is safe.
        context.registerReceiver(bondReceiver, new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
            Context.RECEIVER_EXPORTED);
        connect();
    }

    void cancel() { finish(); }

    private void connect() {
        if (finished) return;
        progress("Connecting…", CONNECT_TIMEOUT);
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE,
            BluetoothDevice.PHY_LE_1M_MASK, main);
        if (gatt == null) fail("Bluetooth could not start a connection.");
    }

    private void progress(String text, long limit) {
        main.removeCallbacks(timeout);
        main.postDelayed(timeout, limit);
        listener.onProgress(text);
    }

    private void finish() {
        if (finished) return;
        finished = true;
        main.removeCallbacksAndMessages(null);
        context.unregisterReceiver(bondReceiver);
        closeGatt();
    }

    private void closeGatt() {
        if (gatt == null) return;
        gatt.disconnect();
        gatt.close();
        gatt = null;
    }

    private void fail(String reason) {
        if (finished) return;
        finish();
        listener.onFailed(reason);
    }

    private final BroadcastReceiver bondReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
            if (finished || !pairing || !device.equals(d)) return;
            int state = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
            if (state == BluetoothDevice.BOND_BONDED) {
                pairing = false;
                if (gatt != null) discover();
                else connect();
            } else if (state == BluetoothDevice.BOND_NONE) {
                fail("Pairing did not complete. Put the meter in pairing mode and try again.");
            }
        }
    };

    private void discover() {
        progress("Reading meter services…", STEP_TIMEOUT);
        if (!gatt.discoverServices()) fail("Could not read the meter's services.");
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        private boolean stale(BluetoothGatt g) { return finished || g != gatt; }

        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
            if (stale(g)) return;
            if (state == BluetoothGatt.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                linked = true;
                if (device.getBondState() == BluetoothDevice.BOND_BONDED) {
                    discover();
                } else {
                    pairing = true;
                    progress("Pairing. Follow the prompts on the phone and meter…", PAIR_TIMEOUT);
                    if (device.getBondState() == BluetoothDevice.BOND_NONE && !device.createBond())
                        fail("Could not start pairing.");
                }
            } else { // Disconnected, or connected with an error.
                closeGatt();
                if (pairing) return; // The bond result decides what happens next.
                if (readings.isEmpty() && retries-- > 0) main.postDelayed(MeterClient.this::connect, 1000);
                else if (!linked) fail("Could not connect to the meter (code " + status + "). Wake it, keep it close and try again.");
                else fail("The meter disconnected (code " + status + "). Nothing from this sync was saved."
                        + (subscribed ? "" : PAIR_AGAIN)); // Dropping before any request often means a lost pairing.
            }
        }

        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            if (stale(g)) return;
            BluetoothGattService s = g.getService(GLUCOSE);
            BluetoothGattCharacteristic m = s == null ? null : s.getCharacteristic(MEASUREMENT);
            racp = s == null ? null : s.getCharacteristic(RACP);
            if (m == null || racp == null) {
                fail("This device does not offer the standard Bluetooth glucose service.");
                return;
            }
            toEnable.clear();
            toEnable.add(m);
            BluetoothGattCharacteristic c = s.getCharacteristic(CONTEXT);
            if (c != null) toEnable.add(c);
            toEnable.add(racp);
            enableNext();
        }

        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            if (stale(g)) return;
            if (status != BluetoothGatt.GATT_SUCCESS) rejected(status);
            else enableNext();
        }

        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            if (!stale(g) && status != BluetoothGatt.GATT_SUCCESS) rejected(status);
        }

        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            if (stale(g)) return;
            try {
                if (MEASUREMENT.equals(c.getUuid())) {
                    Reading r = GlucoseProtocol.measurement(value);
                    readings.put(r.sequence, r);
                    progress("Received " + readings.size() + " readings…", STEP_TIMEOUT);
                } else if (CONTEXT.equals(c.getUuid())) {
                    int[] x = GlucoseProtocol.context(value);
                    meals.put(x[0], x[1]);
                } else if (RACP.equals(c.getUuid())) {
                    int result = GlucoseProtocol.reportResult(value);
                    if (result >= 0) reportFinished(result);
                }
            } catch (IllegalArgumentException e) {
                fail("The meter sent data this app does not understand: " + e.getMessage() + ". Nothing was saved.");
            }
        }
    };

    private void rejected(int status) {
        fail("The meter refused the request (code " + status
            + ")." + PAIR_AGAIN);
    }

    private void enableNext() {
        BluetoothGattCharacteristic c = toEnable.poll();
        if (c == null) {
            subscribed = true;
            request();
            return;
        }
        BluetoothGattDescriptor d = c.getDescriptor(CCCD);
        byte[] on = c == racp ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                              : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
        if (d == null || !gatt.setCharacteristicNotification(c, true)
                || gatt.writeDescriptor(d, on) != BluetoothStatusCodes.SUCCESS)
            fail("Could not turn on readings from the meter.");
    }

    private void request() {
        progress("Requesting readings…", STEP_TIMEOUT);
        byte[] q = anchorSeq < 0 ? GlucoseProtocol.requestAll() : GlucoseProtocol.requestFrom(anchorSeq);
        if (gatt.writeCharacteristic(racp, q, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                != BluetoothStatusCodes.SUCCESS)
            fail("Could not ask the meter for readings.");
    }

    private void reportFinished(int result) {
        boolean ok = result == GlucoseProtocol.RESULT_OK;
        if (!ok && result != GlucoseProtocol.RESULT_NO_RECORDS && anchorSeq < 0) {
            fail("The meter could not send its readings (code " + result + "). Nothing was saved.");
            return;
        }
        if (anchorSeq >= 0) {
            // A partial request must include the last known record. If not, the meter was reset
            // or does not support the filter, so download everything.
            Reading known = readings.get(anchorSeq);
            if (!ok || known == null || !known.baseKey().equals(anchorTime)) {
                anchorSeq = -1;
                readings.clear();
                meals.clear();
                request();
                return;
            }
        }
        if (ok && readings.isEmpty()) {
            fail("The meter reported success but sent no readings. Try again.");
            return;
        }
        for (Map.Entry<Integer, Integer> e : meals.entrySet()) {
            Reading r = readings.get(e.getKey());
            if (r != null) r.meal = e.getValue();
        }
        finish();
        listener.onDone(readings.values());
    }
}
