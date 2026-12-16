package com.r08.ringbridge;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Point;
import android.view.Display;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Receives key events before apps do. Only events from the ring (device name contains the
 * filter, default "R08") are used and swallowed; everything else passes through untouched.
 * For the glasses it also keeps the HID bridge running in the background; on an e-reader it
 * turns the pages itself and the bridge stays off.
 */
public class RingAccessibilityService extends AccessibilityService implements BridgeCore.PageTurner {

    @Override
    protected void onServiceConnected() {
        BridgeCore core = BridgeCore.get(this);
        core.pageTurner = this;
        core.onServiceState(true);
        if (Device.bluetoothAllowed(this)) core.startBridge();
        core.onHidStateChanged();
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        return BridgeCore.get(this).handleKey(event);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        BridgeCore core = BridgeCore.get(this);
        if (core.pageTurner == this) core.pageTurner = null;
        core.onServiceState(false);
        super.onDestroy();
    }

    // ------------------------------------------------------------------ page turns

    @Override
    @SuppressWarnings("deprecation")
    public boolean turn(PageAction action, boolean byTap) {
        if (action == PageAction.BACK) return performGlobalAction(GLOBAL_ACTION_BACK);
        Display display = getSystemService(WindowManager.class).getDefaultDisplay();
        Point size = new Point();
        display.getRealSize(size);
        float y = size.y * 0.5f;
        // Away from the screen edges, where Android's own back gesture starts.
        float left = size.x * 0.15f;
        float right = size.x * 0.85f;
        switch (action) {
            case NEXT: return byTap ? touch(right, right, y, 50) : touch(right, left, y, 150);
            case PREV: return byTap ? touch(left, left, y, 50) : touch(left, right, y, 150);
            case MIDDLE: return touch(size.x * 0.5f, size.x * 0.5f, y, 50);
            default: return false;
        }
    }

    private boolean touch(float fromX, float toX, float y, long ms) {
        Path path = new Path();
        path.moveTo(fromX, y);
        if (toX != fromX) path.lineTo(toX, y);
        return dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, ms)).build(), null, null);
    }
}
