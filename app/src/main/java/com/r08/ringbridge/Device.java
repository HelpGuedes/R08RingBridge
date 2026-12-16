package com.r08.ringbridge;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Locale;

/** What differs between devices and Android versions. */
final class Device {
    private Device() {
    }

    /** Boox readers. Only decides the defaults; both settings can be changed in the app. */
    static boolean isEreader() {
        String s = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.ROOT);
        return s.contains("onyx") || s.contains("boox");
    }

    private static boolean granted(Context c, String permission) {
        return c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** Using paired devices and advertising. Before Android 12 this needs no runtime permission. */
    static boolean bluetoothAllowed(Context c) {
        return Build.VERSION.SDK_INT < 31 || (granted(c, Manifest.permission.BLUETOOTH_CONNECT)
                && granted(c, Manifest.permission.BLUETOOTH_ADVERTISE));
    }

    /** Searching for the ring. Before Android 12 a Bluetooth search needs the location permission. */
    static boolean searchAllowed(Context c) {
        return granted(c, Build.VERSION.SDK_INT < 31 ? Manifest.permission.ACCESS_FINE_LOCATION
                : Manifest.permission.BLUETOOTH_SCAN);
    }

    static String[] permissions() {
        if (Build.VERSION.SDK_INT < 31) return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
        return new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.POST_NOTIFICATIONS};
    }
}
