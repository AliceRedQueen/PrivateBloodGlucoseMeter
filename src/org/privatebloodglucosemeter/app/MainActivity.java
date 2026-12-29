package org.privatebloodglucosemeter.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.database.SQLException;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.ParcelUuid;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.privatebloodglucosemeter.core.Csv;
import org.privatebloodglucosemeter.core.Reading;
import org.privatebloodglucosemeter.core.ZoneStats;

@SuppressLint("MissingPermission") // sync() checks permissions before any Bluetooth call.
public final class MainActivity extends Activity {
    private static final int ASK_PERMISSION = 1, ASK_ENABLE = 2, ASK_FILE = 3;
    private static final String[] PERMISSIONS =
        {Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT};
    /** Time windows for the graph; 0 means every reading. */
    private static final int[] RANGE_DAYS = {1, 7, 14, 30, 90, 0};
    private static final String[] RANGE_LABELS = {"1D", "1W", "2W", "1M", "3M", "All"};
    /** Default zone thresholds in mg/dL; the user can change them. */
    private static final int DEFAULT_LOW = 70, DEFAULT_HIGH = 180;
    private static final String[] CHART_TYPES = {"Donut", "Stacked", "Shares"};
    private static final DateTimeFormatter WHEN =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT);

    private Store store;
    private SharedPreferences prefs;
    private BluetoothAdapter bluetooth;
    private MeterClient client;
    private Runnable stopScan;
    private boolean fullSync, mmol, restyle;
    private int rangeDays = 14, lowMgdl = DEFAULT_LOW, highMgdl = DEFAULT_HIGH;
    private Configuration lastConfig;
    private List<Reading> readings = new ArrayList<>();

    private TextView latest, latestDetail, status;
    private Button syncButton;
    private LinearLayout rangeBar;
    private final Button[] rangeButtons = new Button[RANGE_DAYS.length];
    private GraphView graph;
    private ArrayAdapter<Reading> list;
    private ChartStyle style;
    private ZoneChartView zoneChart;
    private View zoneColumn;
    private CheckBox zoneToggle;
    private Button chartTypeButton;
    private int chartMode;
    private boolean showZoneChart;
    private int accent;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        BluetoothManager m = getSystemService(BluetoothManager.class);
        bluetooth = m == null ? null : m.getAdapter();
        lastConfig = new Configuration(getResources().getConfiguration());
        buildScreen();
        refresh();
        String kept = state == null ? null : state.getString("status");
        status.setText(kept != null ? kept : readings.isEmpty() ? "Put your meter in pairing mode, then tap Sync." : "Ready.");
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("status", idle() ? status.getText().toString()
            : "The last sync was interrupted. Nothing from it was saved.");
    }

    /** Theme, font and language changes need a new screen, but never in the middle of a sync. */
    @Override public void onConfigurationChanged(Configuration now) {
        super.onConfigurationChanged(now);
        int styling = ActivityInfo.CONFIG_UI_MODE | ActivityInfo.CONFIG_FONT_SCALE | ActivityInfo.CONFIG_DENSITY
            | ActivityInfo.CONFIG_LOCALE | ActivityInfo.CONFIG_LAYOUT_DIRECTION | ActivityInfo.CONFIG_FONT_WEIGHT_ADJUSTMENT;
        if ((lastConfig.diff(now) & styling) != 0) restyle = true;
        lastConfig = new Configuration(now);
        restyleWhenIdle();
    }

    private void restyleWhenIdle() {
        // Posted so that a caller can finish updating the status first.
        syncButton.post(() -> { if (restyle && idle() && !isDestroyed()) recreate(); });
    }

    private boolean idle() { return client == null && stopScan == null; }

    /** Pick up colour or setting changes made in SettingsActivity (but not mid-sync). */
    @Override protected void onResume() {
        super.onResume();
        if (graph != null && idle()) refresh();
    }

    @Override protected void onDestroy() {
        if (stopScan != null) stopScan.run();
        if (client != null) client.cancel();
        store.close();
        super.onDestroy();
    }

    // ---- Screen ----

    private void buildScreen() {
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // Set margins up front: the listener is not called if the window has already used all the insets.
        root.setPadding(pad, pad, pad, 0);
        root.setOnApplyWindowInsetsListener((v, w) -> {
            Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left + pad, i.top + pad, i.right + pad, i.bottom);
            return WindowInsets.CONSUMED;
        });

        latest = new TextView(this);
        latest.setTextSize(40);
        latestDetail = new TextView(this);
        status = new TextView(this);
        status.setPadding(0, pad / 2, 0, pad / 2);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        LinearLayout buttons = new LinearLayout(this);
        syncButton = new Button(this);
        syncButton.setText("Sync");
        syncButton.setOnClickListener(v -> { fullSync = false; sync(); });
        Button more = new Button(this);
        more.setText("More");
        more.setOnClickListener(this::showMenu);
        buttons.addView(syncButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2));
        buttons.addView(more, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TypedArray ta = obtainStyledAttributes(new int[] {android.R.attr.colorAccent});
        accent = ta.getColor(0, 0xFF0B8090);
        ta.recycle();

        rangeBar = buildRangeBar();

        // Controls row: zone-chart toggle on the left, chart-type switch on the right.
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        zoneToggle = new CheckBox(this);
        zoneToggle.setText("Zone chart");
        zoneToggle.setOnCheckedChangeListener((b, on) -> {
            showZoneChart = on;
            prefs.edit().putBoolean("showZoneChart", on).apply();
            applyZoneVisibility();
            refreshZoneChart();
        });
        chartTypeButton = new Button(this);
        chartTypeButton.setAllCaps(false);
        chartTypeButton.setOnClickListener(v -> {
            chartMode = (chartMode + 1) % CHART_TYPES.length;
            prefs.edit().putInt("chartMode", chartMode).apply();
            chartTypeButton.setText(CHART_TYPES[chartMode]);
            refreshZoneChart();
        });
        controls.addView(zoneToggle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        controls.addView(chartTypeButton);

        graph = new GraphView(this);
        ListView history = new ListView(this);
        list = new ArrayAdapter<Reading>(this, android.R.layout.simple_list_item_2, android.R.id.text1) {
            @Override public View getView(int pos, View old, ViewGroup parent) {
                View v = super.getView(pos, old, parent);
                Reading r = getItem(pos);
                ((TextView) v.findViewById(android.R.id.text1)).setText(r.text(mmol) + " " + Reading.unit(mmol));
                ((TextView) v.findViewById(android.R.id.text2)).setText(detail(r));
                return v;
            }
        };
        history.setAdapter(list);

        zoneChart = new ZoneChartView(this);
        zoneColumn = zoneChart;

        // Readings on the left, the optional zone chart beside them.
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.addView(history, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2));
        bottom.addView(zoneColumn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));

        root.addView(latest);
        root.addView(latestDetail);
        root.addView(status);
        root.addView(buttons);
        root.addView(rangeBar);
        root.addView(controls);
        root.addView(graph, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 2));
        root.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 3));
        setContentView(root);
    }

    private static String detail(Reading r) {
        String notes = r.notes();
        if (r.time() == null) return notes;
        return WHEN.format(r.time()) + (notes.isEmpty() ? "" : " · " + notes);
    }

    private void refresh() {
        readings = store.all();
        Reading newest = Reading.latest(readings);
        // Until the user picks a unit, follow the meter.
        mmol = prefs.getBoolean("mmol", newest != null && newest.mmol);
        rangeDays = prefs.getInt("rangeDays", 14);
        lowMgdl = prefs.getInt("lowMgdl", DEFAULT_LOW);
        highMgdl = prefs.getInt("highMgdl", DEFAULT_HIGH);
        chartMode = prefs.getInt("chartMode", 0);
        showZoneChart = prefs.getBoolean("showZoneChart", false);
        style = ChartStyle.from(prefs, accent);
        list.clear();
        list.addAll(readings);
        chartTypeButton.setText(CHART_TYPES[chartMode]);
        zoneToggle.setChecked(showZoneChart);
        applyZoneVisibility();
        highlightRange();
        updateCharts();
        if (newest == null) {
            latest.setText("No glucose result");
            latestDetail.setText("");
        } else {
            latest.setText(newest.text(mmol) + " " + Reading.unit(mmol));
            latestDetail.setText(detail(newest));
        }
    }

    private void showMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add("Show " + Reading.unit(!mmol)).setOnMenuItemClickListener(i -> {
            prefs.edit().putBoolean("mmol", !mmol).apply();
            refresh();
            return true;
        });
        m.getMenu().add("Set glucose zones\u2026").setOnMenuItemClickListener(i -> { editZones(); return true; });
        m.getMenu().add("Settings\u2026").setOnMenuItemClickListener(i -> {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        });
        m.getMenu().add("Export CSV").setEnabled(!readings.isEmpty()).setOnMenuItemClickListener(i -> {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv")
                .putExtra(Intent.EXTRA_TITLE, "glucose-" + LocalDate.now() + ".csv"), ASK_FILE);
            return true;
        });
        boolean idle = idle();
        m.getMenu().add("Download everything again").setEnabled(idle).setOnMenuItemClickListener(i -> {
            fullSync = true;
            sync();
            return true;
        });
        m.getMenu().add("Choose another meter").setEnabled(idle).setOnMenuItemClickListener(i -> {
            prefs.edit().remove("meter").remove("anchorSeq").remove("anchorTime").apply();
            sync();
            return true;
        });
        m.show();
    }

    // ---- Graph controls ----

    private LinearLayout buildRangeBar() {
        LinearLayout bar = new LinearLayout(this);
        for (int i = 0; i < RANGE_DAYS.length; i++) {
            final int days = RANGE_DAYS[i];
            Button b = new Button(this);
            b.setText(RANGE_LABELS[i]);
            b.setAllCaps(false);
            b.setTextSize(12);
            b.setContentDescription("Show " + rangeName(days));
            b.setOnClickListener(v -> {
                prefs.edit().putInt("rangeDays", days).apply();
                rangeDays = days;
                highlightRange();
                updateCharts();
            });
            rangeButtons[i] = b;
            bar.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        return bar;
    }

    private void highlightRange() {
        for (int i = 0; i < rangeButtons.length; i++) {
            boolean on = RANGE_DAYS[i] == rangeDays;
            rangeButtons[i].setAlpha(on ? 1f : 0.55f);
            rangeButtons[i].setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
            rangeButtons[i].setSelected(on);
        }
    }

    private void updateCharts() {
        if (style == null) style = ChartStyle.from(prefs, accent);
        graph.show(readings, mmol, rangeDays, lowMgdl, highMgdl, style);
        refreshZoneChart();
    }

    private void refreshZoneChart() {
        if (!showZoneChart || style == null) return;
        zoneChart.show(ZoneStats.of(windowed(), lowMgdl, highMgdl), chartMode, style);
    }

    private void applyZoneVisibility() {
        zoneColumn.setVisibility(showZoneChart ? View.VISIBLE : View.GONE);
        chartTypeButton.setEnabled(showZoneChart);
        chartTypeButton.setAlpha(showZoneChart ? 1f : 0.4f);
    }

    /** The readings inside the selected range (same window the graph opens with). */
    private List<Reading> windowed() {
        if (rangeDays <= 0 || readings.isEmpty()) return readings;
        LocalDateTime newest = null;
        for (Reading r : readings) if (r.baseTime != null) { newest = r.baseTime; break; }
        if (newest == null) return readings;
        LocalDateTime cutoff = newest.minusDays(rangeDays);
        List<Reading> out = new ArrayList<>();
        for (Reading r : readings) if (r.baseTime == null || !r.baseTime.isBefore(cutoff)) out.add(r);
        return out;
    }

    private static String rangeName(int days) {
        switch (days) {
            case 0: return "all readings";
            case 1: return "1 day";
            case 7: return "1 week";
            case 14: return "2 weeks";
            case 30: return "1 month";
            case 90: return "3 months";
            default: return days + " days";
        }
    }

    private void editZones() {
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        String unit = Reading.unit(mmol);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        EditText lowField = zoneField(toUnitText(lowMgdl));
        EditText highField = zoneField(toUnitText(highMgdl));
        box.addView(zoneLabel("Low below (" + unit + ")"));
        box.addView(lowField);
        box.addView(zoneLabel("High above (" + unit + ")"));
        box.addView(highField);
        new AlertDialog.Builder(this)
            .setTitle("Glucose zones")
            .setMessage("Readings below the low value show red, above the high value yellow, in "
                + "between green. These thresholds are your own choice.")
            .setView(box)
            .setPositiveButton("Save", (d, w) -> saveZones(lowField, highField))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private EditText zoneField(String value) {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | (mmol ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setText(value);
        return e;
    }

    private TextView zoneLabel(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        return t;
    }

    private void saveZones(EditText lowField, EditText highField) {
        try {
            int lo = toMgdl(Double.parseDouble(lowField.getText().toString().trim()));
            int hi = toMgdl(Double.parseDouble(highField.getText().toString().trim()));
            if (lo <= 0 || hi <= lo) {
                status.setText("Enter a low below the high, both above zero.");
                return;
            }
            prefs.edit().putInt("lowMgdl", lo).putInt("highMgdl", hi).apply();
            lowMgdl = lo;
            highMgdl = hi;
            updateCharts();
        } catch (NumberFormatException e) {
            status.setText("Enter numbers for the glucose zones.");
        }
    }

    /** A canonical mg/dL threshold shown in the current unit. */
    private String toUnitText(int mgdl) {
        if (!mmol) return String.valueOf(mgdl);
        return new java.math.BigDecimal(mgdl)
            .divide(new java.math.BigDecimal("18.0156"), 1, java.math.RoundingMode.HALF_UP)
            .toPlainString();
    }

    /** A threshold typed in the current unit, back to canonical mg/dL. */
    private int toMgdl(double shown) {
        return (int) Math.round(mmol ? shown * 18.0156 : shown);
    }

    // ---- Sync ----

    private void sync() {
        if (!idle()) return;
        if (bluetooth == null) {
            status.setText("This phone has no Bluetooth.");
            return;
        }
        for (String p : PERMISSIONS) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(PERMISSIONS, ASK_PERMISSION);
                return;
            }
        }
        if (!bluetooth.isEnabled()) {
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), ASK_ENABLE);
            return;
        }
        String saved = prefs.getString("meter", null);
        for (BluetoothDevice d : bluetooth.getBondedDevices()) {
            if (d.getAddress().equals(saved)) {
                download(d);
                return;
            }
        }
        scan();
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code != ASK_PERMISSION || results.length == 0) return;
        for (int r : results) {
            if (r != PackageManager.PERMISSION_GRANTED) {
                status.setText("Bluetooth (Nearby devices) permission is needed to reach the meter. "
                    + "You can allow it in Android's app settings.");
                return;
            }
        }
        sync();
    }

    private void scan() {
        BluetoothLeScanner scanner = bluetooth.getBluetoothLeScanner();
        if (scanner == null) {
            status.setText("Bluetooth is off.");
            return;
        }
        List<BluetoothDevice> found = new ArrayList<>();
        ArrayAdapter<String> names = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        ScanCallback cb = new ScanCallback() {
            @Override public void onScanResult(int type, ScanResult r) {
                ScanRecord rec = r.getScanRecord();
                String name = rec == null ? null : rec.getDeviceName();
                if (name == null) name = r.getDevice().getName();
                boolean glucose = rec != null && rec.getServiceUuids() != null
                    && rec.getServiceUuids().contains(new ParcelUuid(MeterClient.GLUCOSE));
                boolean contour = name != null && name.toLowerCase(Locale.ROOT).startsWith("contour");
                if ((glucose || contour) && !found.contains(r.getDevice())) {
                    found.add(r.getDevice());
                    names.add((name == null ? "Glucose meter" : name) + "\n" + r.getDevice().getAddress());
                }
            }
            @Override public void onScanFailed(int error) {
                if (stopScan != null) stopScan.run();
                status.setText("Bluetooth scan failed (code " + error + ").");
            }
        };
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Looking for meters…")
            .setAdapter(names, (d, i) -> {
                if (stopScan != null) stopScan.run();
                download(found.get(i));
            })
            .setNegativeButton("Cancel", null)
            .create();
        stopScan = () -> {
            stopScan = null;
            if (bluetooth.isEnabled()) scanner.stopScan(cb);
            dialog.dismiss();
            busy(false);
        };
        dialog.setOnDismissListener(d -> {
            if (stopScan != null) {
                stopScan.run();
                status.setText("No meter chosen.");
            }
        });
        status.setText("Put the meter in pairing mode and pick it from the list.");
        busy(true);
        dialog.show();
        scanner.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb);
    }

    private void download(BluetoothDevice device) {
        boolean same = device.getAddress().equals(prefs.getString("meter", null));
        int anchor = same && !fullSync ? prefs.getInt("anchorSeq", -1) : -1;
        busy(true);
        client = new MeterClient(this, device, anchor, prefs.getString("anchorTime", ""), new MeterClient.Listener() {
            @Override public void onProgress(String text) { status.setText(text); }

            @Override public void onDone(Collection<Reading> got) {
                client = null;
                busy(false);
                long added;
                try {
                    added = store.save(got);
                } catch (SQLException e) {
                    status.setText("Could not save the readings. Check the phone's free storage, then sync again.");
                    return;
                }
                Reading last = null;
                for (Reading r : got) if (last == null || r.sequence > last.sequence) last = r;
                SharedPreferences.Editor e = prefs.edit().putString("meter", device.getAddress());
                if (last == null || last.baseTime == null) e.remove("anchorSeq").remove("anchorTime");
                else e.putInt("anchorSeq", last.sequence).putString("anchorTime", last.baseKey());
                e.apply();
                refresh();
                status.setText(got.isEmpty() ? "The meter has no stored readings."
                    : added == 0 ? "Up to date." : "Added " + added + (added == 1 ? " reading." : " readings."));
            }

            @Override public void onFailed(String reason) {
                client = null;
                busy(false);
                status.setText(reason);
            }
        });
        client.start();
    }

    private void busy(boolean on) {
        syncButton.setEnabled(!on);
        syncButton.setKeepScreenOn(on);
        if (!on) restyleWhenIdle();
    }

    // ---- Results ----

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == ASK_ENABLE) {
            if (result == RESULT_OK) sync();
            else status.setText("Bluetooth is off.");
        } else if (code == ASK_FILE && result == RESULT_OK && data != null && data.getData() != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                if (out == null) throw new IOException("the file could not be opened");
                out.write(Csv.export(readings).getBytes(StandardCharsets.UTF_8));
                status.setText("Exported " + readings.size() + " readings.");
            } catch (IOException e) {
                status.setText("Export failed: " + e.getMessage());
            }
        }
    }
}
