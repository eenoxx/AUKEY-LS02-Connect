package com.nox.aukeyls02;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Owns the watch connection, so it outlives the screens. */
public class BleService extends Service {
    static BleService self;
    static final StringBuilder LOG = new StringBuilder();
    static String status = "Not connected";
    static Runnable onChange;

    private static final UUID CCCD = id("2902"), BATTERY = id("2a19");
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Op> queue = new ArrayDeque<>();
    private boolean busy, listening;
    private BluetoothGatt gatt;
    private String address;
    private final Runnable retry = () -> open(true);

    private interface Op { boolean start(); }

    private static UUID id(String s) { return UUID.fromString("0000" + s + "-0000-1000-8000-00805f9b34fb"); }

    private final BroadcastReceiver bluetooth = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int s = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0);
            if (s == BluetoothAdapter.STATE_TURNING_OFF) { ui.removeCallbacks(retry); close(); state("Bluetooth is off"); }
            if (s == BluetoothAdapter.STATE_ON) open(true);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        self = this;
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("watch", "Watch connection", NotificationManager.IMPORTANCE_LOW));
        registerReceiver(bluetooth, new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED));
    }

    @Override public int onStartCommand(Intent i, int flags, int startId) {
        SharedPreferences p = getSharedPreferences("link", 0);
        if (i != null && "stop".equals(i.getAction())) {
            p.edit().clear().apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        String wanted = i == null ? null : i.getStringExtra("address");
        if (wanted != null) p.edit().putString("address", wanted).apply();
        address = p.getString("address", null);
        if (address == null) { stopSelf(); return START_NOT_STICKY; }
        startForeground(1, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        if (wanted != null || gatt == null) open(false);
        return START_STICKY;
    }

    private Notification notice() {
        PendingIntent show = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, BleService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "watch")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("AUKEY LS02 Connect").setContentText(status)
                .setContentIntent(show).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Disconnect", stop).build())
                .build();
    }

    private void open(boolean auto) {
        ui.removeCallbacks(retry);
        close();
        BluetoothAdapter a = getSystemService(BluetoothManager.class).getAdapter();
        if (address == null || a == null || !a.isEnabled()) { state("Bluetooth is off"); return; }
        state(auto ? "Waiting for the watch" : "Connecting");
        gatt = a.getRemoteDevice(address).connectGatt(this, auto, callback, BluetoothDevice.TRANSPORT_LE);
    }

    private void close() {
        queue.clear();
        busy = false;
        if (gatt != null) { gatt.close(); gatt = null; }
    }

    @Override public void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (gatt != null) gatt.disconnect();
        close();
        unregisterReceiver(bluetooth);
        self = null;
        state("Not connected");
        stopForeground(true);
        getSystemService(NotificationManager.class).cancel(1);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    private void say(String s) {
        ui.post(() -> {
            LOG.append(new SimpleDateFormat("HH:mm:ss.SSS ", Locale.US).format(new Date())).append(s).append('\n');
            if (LOG.length() > 30000) LOG.delete(0, 10000);
            if (onChange != null) onChange.run();
        });
    }

    private void state(String s) {
        status = s;
        if (self != null) getSystemService(NotificationManager.class).notify(1, notice());
        say(s);
    }

    // Android allows one GATT operation at a time, so they are queued.
    private void add(BooleanSupplierOp op) { queue.add(op); next(); }
    private void next() {
        while (!busy && !queue.isEmpty()) busy = queue.poll().start();
    }
    private void done() { ui.post(() -> { busy = false; next(); }); }

    void readAll() {
        if (gatt == null) return;
        for (BluetoothGattService s : gatt.getServices())
            for (BluetoothGattCharacteristic c : s.getCharacteristics())
                if ((c.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ) != 0)
                    add(() -> gatt.readCharacteristic(c));
    }

    // Writes only the standard 0x2902 "send me notifications" switch, never a watch command.
    void listen() {
        if (gatt == null) return;
        listening = true;
        for (BluetoothGattService s : gatt.getServices())
            for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                BluetoothGattDescriptor d = c.getDescriptor(CCCD);
                if ((c.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0 || d == null) continue;
                add(() -> {
                    gatt.setCharacteristicNotification(c, true);
                    d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    return gatt.writeDescriptor(d);
                });
            }
    }

    void send(byte[] data) {
        BluetoothGattService s = gatt == null ? null : gatt.getService(id("55ff"));
        BluetoothGattCharacteristic c = s == null ? null : s.getCharacteristic(id("33f1"));
        if (c == null) { say("Connect to the watch first"); return; }
        listen();
        add(() -> { say("WRITE 33F1 = " + hex(data)); c.setValue(data); return gatt.writeCharacteristic(c); });
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int code, int newState) {
            ui.post(() -> {
                if (g != gatt) return;
                if (newState == BluetoothProfile.STATE_CONNECTED && code == BluetoothGatt.GATT_SUCCESS) {
                    state("Connected");
                    g.discoverServices();
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    say("Disconnected, code " + code);
                    close();
                    state("Reconnecting");
                    ui.postDelayed(retry, 3000);
                }
            });
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int code) {
            if (code != BluetoothGatt.GATT_SUCCESS) { state("Discovery failed: " + code); return; }
            for (BluetoothGattService s : g.getServices()) {
                say("Service " + s.getUuid());
                for (BluetoothGattCharacteristic c : s.getCharacteristics())
                    say("  " + c.getUuid() + " properties=0x" + Integer.toHexString(c.getProperties()));
            }
            { say("Services listed"); if (listening) ui.post(BleService.this::listen); }
        }
        @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int code) {
            byte[] v = c.getValue();
            if (code != 0) say("READ " + c.getUuid() + " failed: " + code);
            else if (BATTERY.equals(c.getUuid()) && v.length > 0) { say("Battery: " + (v[0] & 0xFF) + "%"); FitnessRepository.saveBattery(BleService.this, v[0] & 0xFF); }
            else say("READ " + c.getUuid() + " = " + hex(v));
            done();
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int code) {
            say("Write status=" + code);
            done();
        }
        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int code) {
            say("Listening " + d.getCharacteristic().getUuid() + " status=" + code);
            done();
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            say("NOTIFY " + c.getUuid() + " = " + hex(c.getValue()));
        }
    };

    private static String hex(byte[] v) {
        if (v == null || v.length == 0) return "(empty)";
        StringBuilder s = new StringBuilder();
        for (byte x : v) s.append(String.format("%02X ", x));
        return s.toString().trim();
    }
}
