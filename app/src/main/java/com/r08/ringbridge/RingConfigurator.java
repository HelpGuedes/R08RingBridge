package com.r08.ringbridge;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Build;
import android.os.Handler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Sets or reads the R08's touch mode over its QRing UART service (the same 0x3B commands QRing uses):
 *   set:  3B 02 00 <appType> <sleepMin>,  gesture off 3B 02 01 00 00,  wake 3B 02 02 <appType> 01
 *   read: 3B 01 00  -> reply 3B 01 00 <appType> <sleepMin> ...
 *   what moving the ring does: set 3B 02 01 <type>, read 3B 01 01 -> reply 3B 01 01 <type> <strength>
 * The ring drops the BLE link right after a mode change, so the sequence reconnects and continues,
 * and only reports success when the read-back shows the requested mode.
 */
final class RingConfigurator {
    static final int MODE_MUSIC = 1;
    static final int MODE_EBOOK = 4;
    /**
     * Movement type that does nothing. Not 0: the custom firmware that counts taps turns 0 into 1 ("send a
     * key") each time the touch area wakes, but leaves every other type alone. Lost when the ring restarts.
     */
    static final int MOTION_SILENT = 9;
    static final int MOTION_FIRMWARE = 0; // whatever the firmware does by itself
    private static final int MODE = 0;
    private static final int MOTION = 1;
    private static final int SLEEP_MINUTES = 5;
    private static final int MAX_ATTEMPTS = 4;
    /** How often a mode is sent again when the ring answers but reports another mode. */
    private static final int MAX_RESENDS = 2;
    private static final long RESEND_DELAY_MS = 1500;
    private static final long OVERALL_TIMEOUT_MS = 40000;

    private static final UUID UART_SERVICE = UUID.fromString("6e40fff0-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID UART_WRITE = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID UART_NOTIFY = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    interface Listener {
        void onRingLog(String message);

        void onRingMode(int appType);

        /** The ring answered every time but stayed in another mode. */
        void onRingModeRefused(int appType);

        /** The movement type read from the ring, or -1 when it couldn't be set. */
        void onRingMotion(int type);
    }

    private final Context context;
    private final Handler handler;
    private final Listener listener;

    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic writeChar;
    private final List<byte[]> queue = new ArrayList<>();
    private int next;            // index of the next packet to send
    private int targetMode = -1; // -1 = read only
    private int what = MODE;     // which of the two settings is being read back
    private int motionType = MOTION_FIRMWARE; // sent along with every mode change
    private int attempts;
    private int resends;
    private boolean busy;

    private final Runnable timeout = new Runnable() {
        @Override public void run() { finish("ring didn't answer in time. Is it connected to the phone, not the e-reader?"); }
    };

    private final Runnable resend = new Runnable() {
        @Override public void run() {
            if (!busy || gatt == null) return; // the link dropped meanwhile: connect() carries on
            next = 0;
            sendNext();
        }
    };

    RingConfigurator(Context context, Handler handler, Listener listener) {
        this.context = context.getApplicationContext();
        this.handler = handler;
        this.listener = listener;
    }

    boolean isBusy() {
        return busy;
    }

    /** Name of a touch mode, as numbered by QRing's own mode picker. */
    static String modeName(int appType) {
        switch (appType) {
            case 0: return "Off";
            case MODE_MUSIC: return "Music";
            case 2: return "Short video";
            case 3: return "Tasbih";
            case MODE_EBOOK: return "E-book";
            case 5: return "Camera";
            default: return "Mode " + appType;
        }
    }

    /** Switch the ring to the given touch mode (1 = Music, 4 = E-book) and verify it. */
    void setMode(int appType, String ringNameFilter) {
        if (busy) return;
        what = MODE;
        queue.clear();
        queue.add(packet(0x3B, 0x02, 0x00, appType, SLEEP_MINUTES));
        queue.add(packet(0x3B, 0x02, 0x01, motionType, 0x00));
        queue.add(packet(0x3B, 0x02, 0x02, appType, 0x01));
        queue.add(packet(0x3B, 0x01, 0x00));
        targetMode = appType;
        start(ringNameFilter, "setting ring to mode " + appType + " (" + modeName(appType) + ")");
    }

    /** Read the ring's current touch mode. */
    void readMode(String ringNameFilter) {
        if (busy) return;
        what = MODE;
        queue.clear();
        queue.add(packet(0x3B, 0x01, 0x00));
        targetMode = -1;
        start(ringNameFilter, "reading ring mode");
    }

    void setMotionType(int type) {
        motionType = type;
    }

    /** Checks what moving the ring does and changes it to the wanted type if needed. */
    void applyMotion(String ringNameFilter) {
        if (busy) return;
        what = MOTION;
        queue.clear();
        queue.add(packet(0x3B, 0x02, 0x01, motionType, 0x00));
        queue.add(packet(0x3B, 0x01, 0x01));
        targetMode = motionType;
        resends = -1; // the first answer only tells whether there is anything to do
        start(ringNameFilter, null);
        if (busy) next = 1; // read first
    }

    // ------------------------------------------------------------------ sequence

    private void start(String filter, String message) {
        BluetoothDevice ring = findRing(filter);
        if (ring == null) {
            log("ring not found among this phone's paired devices (name containing \"" + filter + "\")");
            if (what == MOTION) listener.onRingMotion(-1);
            return;
        }
        busy = true;
        next = 0;
        attempts = 0;
        if (what == MODE) resends = 0;
        if (message != null) log(message);
        handler.postDelayed(timeout, OVERALL_TIMEOUT_MS);
        connect(ring);
    }

    private BluetoothDevice findRing(String filter) {
        try {
            BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            if (adapter == null || !adapter.isEnabled()) return null;
            String f = filter == null ? "" : filter.trim().toLowerCase();
            for (BluetoothDevice d : adapter.getBondedDevices()) {
                String n = d.getName();
                if (n != null && !f.isEmpty() && n.toLowerCase().contains(f)) return d;
            }
        } catch (SecurityException e) {
            log("missing Bluetooth permission");
        }
        return null;
    }

    private void connect(final BluetoothDevice ring) {
        attempts++;
        // After a drop the mode packet was most likely applied (the drop is how the ring applies it):
        // continue with the rest; the final read-back decides whether a full retry is needed.
        if (attempts > 1 && next == 0 && targetMode >= 0) next = 1;
        // Everything was sent but the answer never came: ask again.
        if (next >= queue.size()) next = queue.size() - 1;
        if (attempts > MAX_ATTEMPTS) {
            finish("gave up after " + MAX_ATTEMPTS + " connection attempts");
            return;
        }
        try {
            gatt = ring.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE);
        } catch (SecurityException e) {
            finish("missing Bluetooth permission");
        }
    }

    private void sendNext() {
        if (gatt == null || writeChar == null) return;
        if (next >= queue.size()) return; // waiting for the read-back reply
        byte[] p = queue.get(next);
        try {
            boolean ok;
            if (Build.VERSION.SDK_INT >= 33) {
                ok = gatt.writeCharacteristic(writeChar, p, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                        == BluetoothGatt.GATT_SUCCESS;
            } else {
                ok = legacyWrite(p);
            }
            if (!ok) log("write " + (next + 1) + " not accepted yet, will retry after reconnect");
        } catch (SecurityException e) {
            finish("missing Bluetooth permission");
        }
    }

    @SuppressWarnings("deprecation")
    private boolean legacyWrite(byte[] p) {
        writeChar.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
        writeChar.setValue(p);
        return gatt.writeCharacteristic(writeChar);
    }

    @SuppressWarnings("deprecation")
    private boolean enableNotifications(BluetoothGattCharacteristic notify) {
        gatt.setCharacteristicNotification(notify, true);
        BluetoothGattDescriptor d = notify.getDescriptor(CCCD);
        if (d == null) return false;
        if (Build.VERSION.SDK_INT >= 33) {
            return gatt.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothGatt.GATT_SUCCESS;
        }
        d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
        return gatt.writeDescriptor(d);
    }

    private void onReply(byte[] v) {
        if (v == null || v.length < 5 || (v[0] & 0xFF) != 0x3B || v[1] != 0x01 || v[2] != what) return;
        if (what == MOTION) {
            onMotionReply(v[3] & 0xFF);
            return;
        }
        int mode = v[3] & 0xFF;
        listener.onRingMode(mode);
        if (targetMode < 0) {
            finish(null);
            log("ring touch mode = " + mode + " (" + modeName(mode) + ")");
        } else if (mode == targetMode) {
            finish(null);
            log("ring is now in mode " + mode + " (" + modeName(mode) + ")"
                    + (mode == MODE_MUSIC ? ". Taps and slides go to the bridge" : ". The bridge is paused until Music mode"));
        } else if (resends < MAX_RESENDS) {
            resends++;
            log("ring still reports mode " + mode + " (" + modeName(mode) + "), sending " + targetMode + " again ("
                    + resends + " of " + MAX_RESENDS + ")");
            // Wait first: the answer can arrive before Android confirms the write, and the ring may need
            // a moment to apply the mode. Until then nothing is left to send.
            next = queue.size();
            handler.removeCallbacks(resend);
            handler.postDelayed(resend, RESEND_DELAY_MS);
        } else {
            int refused = targetMode;
            finish(null);
            log("the ring stayed in " + modeName(mode) + " mode. The firmware on it doesn't accept "
                    + modeName(refused));
            listener.onRingModeRefused(refused);
        }
    }

    private void onMotionReply(int type) {
        if (type == motionType) {
            finish(null);
            log(type == MOTION_SILENT ? "movement is off: the ring sends nothing when it moves"
                    : "movement is left to the ring's firmware");
            listener.onRingMotion(type);
        } else if (resends < MAX_RESENDS) {
            resends++;
            if (resends > 0) log("movement type is still " + type + ", sending " + motionType + " again");
            next = queue.size();
            handler.removeCallbacks(resend);
            handler.postDelayed(resend, resends == 0 ? 200 : RESEND_DELAY_MS);
        } else {
            finish(null);
            log("movement: the ring kept type " + type);
            listener.onRingMotion(-1);
        }
    }

    private void finish(String error) {
        handler.removeCallbacks(timeout);
        handler.removeCallbacks(resend);
        if (error != null) log((what == MOTION ? "movement: " : "ring mode: ") + error);
        busy = false;
        closeGatt();
        if (error != null && what == MOTION) listener.onRingMotion(-1);
    }

    private void closeGatt() {
        BluetoothGatt g = gatt;
        gatt = null;
        writeChar = null;
        if (g == null) return;
        try {
            g.disconnect();
            g.close();
        } catch (SecurityException ignored) {
        }
    }

    // ------------------------------------------------------------------ GATT callbacks (binder threads)

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(final BluetoothGatt g, int status, final int newState) {
            handler.post(new Runnable() {
                @Override public void run() {
                    if (!busy || g != gatt) return;
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        try {
                            g.discoverServices();
                        } catch (SecurityException e) {
                            finish("missing Bluetooth permission");
                        }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        // Expected right after a mode change: reconnect and continue.
                        final BluetoothDevice ring = g.getDevice();
                        closeGatt();
                        log("ring dropped the link (normal after a mode change), reconnecting");
                        handler.postDelayed(new Runnable() {
                            @Override public void run() { if (busy) connect(ring); }
                        }, 1500);
                    }
                }
            });
        }

        @Override
        public void onServicesDiscovered(final BluetoothGatt g, int status) {
            handler.post(new Runnable() {
                @Override public void run() {
                    if (!busy || g != gatt) return;
                    BluetoothGattService s = g.getService(UART_SERVICE);
                    BluetoothGattCharacteristic w = s == null ? null : s.getCharacteristic(UART_WRITE);
                    BluetoothGattCharacteristic n = s == null ? null : s.getCharacteristic(UART_NOTIFY);
                    if (w == null || n == null) {
                        finish("this ring has no QRing command service");
                        return;
                    }
                    writeChar = w;
                    try {
                        if (!enableNotifications(n)) sendNext(); // continue even if the CCCD write is refused
                    } catch (SecurityException e) {
                        finish("missing Bluetooth permission");
                    }
                }
            });
        }

        @Override
        public void onDescriptorWrite(final BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            handler.post(new Runnable() {
                @Override public void run() { if (busy && g == gatt) sendNext(); }
            });
        }

        @Override
        public void onCharacteristicWrite(final BluetoothGatt g, BluetoothGattCharacteristic c, final int status) {
            handler.post(new Runnable() {
                @Override public void run() {
                    if (!busy || g != gatt) return;
                    if (status == BluetoothGatt.GATT_SUCCESS) next++;
                    sendNext();
                }
            });
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, final byte[] value) {
            handler.post(new Runnable() {
                @Override public void run() { if (busy) onReply(value); }
            });
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            if (Build.VERSION.SDK_INT >= 33) return; // handled by the method above
            final byte[] value = c.getValue();
            handler.post(new Runnable() {
                @Override public void run() { if (busy) onReply(value); }
            });
        }
    };

    // ------------------------------------------------------------------ helpers

    static byte[] packet(int... head) {
        byte[] b = new byte[16];
        int sum = 0;
        for (int i = 0; i < head.length && i < 15; i++) {
            b[i] = (byte) head[i];
            sum += head[i] & 0xFF;
        }
        b[15] = (byte) sum;
        return b;
    }

    private void log(String m) {
        listener.onRingLog(m);
    }
}
