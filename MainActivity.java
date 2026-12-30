package com.nox.aukeyls02;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private static final String WATCH = "78:02:B7:15:39:6D";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Set<String> seen = new HashSet<>();
    private final Runnable stopper = this::stopScan;
    private BluetoothLeScanner scanner;
    private TextView status, log;
    private LinearLayout devices;


    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 64, 32, 32);
        status = new TextView(this);
        status.setTextSize(20);
        status.setText("Not connected");
        root.addView(status);
        button(root, "Scan", this::scan);
        devices = new LinearLayout(this);
        devices.setOrientation(LinearLayout.VERTICAL);
        root.addView(devices);
        button(root, "Read values", () -> use(BleService::readAll));
        button(root, "Listen for notifications", () -> use(BleService::listen));
        button(root, "Pair (experimental)", () -> confirm("Send the Haylou pairing request?", () -> use(w -> w.send(WatchProtocol.pairRequest()))));
        button(root, "Sync time (after pairing)", () -> confirm("Send the phone time to the watch?", () -> use(w -> w.send(WatchProtocol.setTime(Calendar.getInstance())))));
        button(root, "Disconnect", () -> { getSharedPreferences("link", 0).edit().clear().apply(); stopService(new Intent(this, BleService.class)); });
        button(root, "Battery settings", () -> startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        button(root, "Copy log", () -> ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                .setPrimaryClip(ClipData.newPlainText("log", log.getText())));
        log = new TextView(this);
        log.setTextIsSelectable(true);
        root.addView(log);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private void button(LinearLayout parent, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        parent.addView(b);
    }

    private void say(String s) {
        BleService.LOG.append(s).append('\n');
        refresh();
    }

    private void state(String s) { status.setText(s); say(s); }

    private boolean allowed() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}, 1);
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) return false;
        }
        String[] need = Build.VERSION.SDK_INT >= 31
                ? new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                : new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
        for (String p : need) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(need, 1);
                return false;
            }
        }
        return true;
    }

    private final ScanCallback found = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            BluetoothDevice d = r.getDevice();
            if (!seen.add(d.getAddress())) return;
            boolean target = WATCH.equals(d.getAddress());
            String name = r.getScanRecord() == null ? null : r.getScanRecord().getDeviceName();
            Button b = new Button(MainActivity.this);
            b.setAllCaps(false);
            b.setText((target ? "★ YOUR WATCH\n" : "") + (name == null ? "(no name)" : name)
                    + "\n" + d.getAddress() + "  " + r.getRssi() + " dBm");
            b.setOnClickListener(v -> connect(d));
            devices.addView(b, target ? 0 : devices.getChildCount());
            if (target && r.getScanRecord() != null) say("Advertising: " + hex(r.getScanRecord().getBytes()));
        }
        @Override public void onScanFailed(int code) { state("Scan failed: " + code); }
    };

    private void scan() {
        if (!allowed()) return;
        BluetoothAdapter a = ((BluetoothManager) getSystemService(BLUETOOTH_SERVICE)).getAdapter();
        if (a == null || !a.isEnabled()) { state("Turn Bluetooth on, then tap Scan"); return; }
        stopScan();
        seen.clear();
        devices.removeAllViews();
        scanner = a.getBluetoothLeScanner();
        scanner.startScan(found);
        state("Scanning for 12 seconds");
        ui.postDelayed(stopper, 12000);
    }

    private void stopScan() {
        ui.removeCallbacks(stopper);
        if (scanner != null) { scanner.stopScan(found); scanner = null; status.setText("Scan finished"); }
    }

    private void connect(BluetoothDevice d) {
        stopScan();
        startForegroundService(new Intent(this, BleService.class).putExtra("address", d.getAddress()));
    }

    private void use(java.util.function.Consumer<BleService> action) {
        if (BleService.self == null) say("Connect to the watch first");
        else action.accept(BleService.self);
    }

    private void refresh() {
        status.setText(BleService.status);
        log.setText(BleService.LOG);
    }

    @Override protected void onResume() { super.onResume(); BleService.onChange = this::refresh; refresh(); }
    @Override protected void onPause() { BleService.onChange = null; super.onPause(); }
    @Override protected void onDestroy() { stopScan(); super.onDestroy(); }

    private void confirm(String question, Runnable yes) {
        new android.app.AlertDialog.Builder(this).setMessage(question + "\nUntested on AUKEY watches.")
                .setPositiveButton("Send", (d, i) -> yes.run()).setNegativeButton("Cancel", null).show();
    }
    private static String hex(byte[] v) {
        if (v == null || v.length == 0) return "(empty)";
        StringBuilder s = new StringBuilder();
        for (byte x : v) s.append(String.format("%02X ", x));
        return s.toString().trim();
    }
}
