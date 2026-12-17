package com.r08.ringbridge;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.os.Handler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds nearby Bluetooth LE devices and pairs the ring with this phone. All calls on the main thread. */
final class RingPairing {
    private static final long SEARCH_MS = 20000;

    static final class Found {
        final BluetoothDevice device;
        final String name;
        final boolean ring;

        Found(BluetoothDevice device, String name, boolean ring) {
            this.device = device;
            this.name = name;
            this.ring = ring;
        }
    }

    private final Context context;
    private final Handler handler;
    private final BridgeCore core;
    private final Map<String, Found> found = new LinkedHashMap<>();
    private final Runnable stop = this::stopSearch;
    private ScanCallback callback;
    private String pairingAddress;
    private String message = "";

    RingPairing(Context context, Handler handler, BridgeCore core) {
        this.context = context;
        this.handler = handler;
        this.core = core;
    }

    boolean hasPermission() {
        return Device.searchAllowed(context);
    }

    boolean isSearching() {
        return callback != null;
    }

    /** What the last search or pairing came to; empty when there is nothing to say. */
    String message() {
        return message;
    }

    /** Nearby devices that are not paired yet, likely rings first. */
    List<Found> found() {
        List<Found> list = new ArrayList<>();
        for (Found f : found.values()) if (f.ring) list.add(f);
        for (Found f : found.values()) if (!f.ring) list.add(f);
        return list;
    }

    /** Name of the paired ring, or null. Uses the same name filter as the ring's keys. */
    String pairedRing() {
        BluetoothAdapter a = adapter();
        if (a == null) return null;
        try {
            for (BluetoothDevice d : a.getBondedDevices()) {
                if (isRing(d.getName())) return d.getName();
            }
        } catch (SecurityException ignored) {
        }
        return null;
    }

    void search() {
        stopSearch();
        BluetoothAdapter a = adapter();
        BluetoothLeScanner scanner = a == null || !a.isEnabled() ? null : a.getBluetoothLeScanner();
        if (scanner == null) {
            say("Turn Bluetooth on first");
            return;
        }
        found.clear();
        message = "";
        if (!hasPermission()) { // older Android finds nothing without saying why
            say(android.os.Build.VERSION.SDK_INT < 31 ? "The search needs the Location permission, with Location on"
                    : "The search needs the Nearby devices permission");
            return;
        }
        final ScanCallback cb = new ScanCallback() {
            @Override public void onScanResult(int type, ScanResult result) {
                handler.post(() -> add(result));
            }

            @Override public void onScanFailed(int error) {
                handler.post(() -> {
                    callback = null;
                    handler.removeCallbacks(stop);
                    say("The search failed (error " + error + "). Wait half a minute and try again");
                });
            }
        };
        try {
            scanner.startScan(null, new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb);
            callback = cb;
            core.log("pairing: searching for the ring");
            handler.postDelayed(stop, SEARCH_MS);
        } catch (SecurityException e) {
            say("The search needs the Nearby devices permission");
        }
    }

    void stopSearch() {
        handler.removeCallbacks(stop);
        if (callback == null) return;
        ScanCallback cb = callback;
        callback = null;
        try {
            BluetoothAdapter a = adapter();
            BluetoothLeScanner scanner = a == null || !a.isEnabled() ? null : a.getBluetoothLeScanner();
            if (scanner != null) scanner.stopScan(cb);
        } catch (SecurityException ignored) {
        }
        boolean ring = false;
        for (Found f : found.values()) ring |= f.ring;
        if (!ring && pairingAddress == null && pairedRing() == null) {
            message = "No ring found. Tap it to wake it, and make sure no other device is using it";
        }
        core.onPairingChanged();
    }

    void pair(BluetoothDevice device) {
        stopSearch();
        pairingAddress = device.getAddress();
        try {
            if (device.createBond()) say("Pairing");
            else fail();
        } catch (SecurityException e) {
            fail();
        }
    }

    /** From the bond broadcast BridgeCore already listens to. */
    void onBond(BluetoothDevice device, int state, int previous) {
        if (!device.getAddress().equals(pairingAddress)) return;
        if (state == BluetoothDevice.BOND_BONDED) {
            pairingAddress = null;
            Found f = found.remove(device.getAddress());
            if (f != null && !f.ring) {
                say("Paired " + f.name + ", but its name doesn't contain \"" + core.ringFilter()
                        + "\". If it is the ring, change that under Ring name");
            } else {
                say("Paired. If it doesn't connect in a few seconds, open Bluetooth settings and tap its name there: "
                        + "Android only lets its own settings connect it");
            }
        } else if (state == BluetoothDevice.BOND_NONE && previous == BluetoothDevice.BOND_BONDING) {
            fail();
        }
    }

    private void fail() {
        pairingAddress = null;
        say("Pairing failed. Wake the ring with a tap and try again");
    }

    private void add(ScanResult result) {
        if (callback == null) return;
        String name = result.getScanRecord() == null ? null : result.getScanRecord().getDeviceName();
        BluetoothDevice d = result.getDevice();
        try {
            if (name == null) name = d.getName();
            if (d.getBondState() == BluetoothDevice.BOND_BONDED) return;
        } catch (SecurityException ignored) {
        }
        if (name == null || name.trim().isEmpty() || found.containsKey(d.getAddress())) return;
        boolean ring = isRing(name);
        found.put(d.getAddress(), new Found(d, name.trim(), ring));
        if (ring) core.log("pairing: found " + name.trim());
        core.onPairingChanged();
    }

    private boolean isRing(String name) {
        String filter = core.ringFilter().trim().toLowerCase(Locale.ROOT);
        return name != null && !filter.isEmpty() && name.toLowerCase(Locale.ROOT).contains(filter);
    }

    private void say(String text) {
        message = text;
        core.log("pairing: " + text);
        core.onPairingChanged();
    }

    private BluetoothAdapter adapter() {
        BluetoothManager bm = context.getSystemService(BluetoothManager.class);
        return bm == null ? null : bm.getAdapter();
    }
}
