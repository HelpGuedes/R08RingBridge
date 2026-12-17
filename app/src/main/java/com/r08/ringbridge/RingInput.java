package com.r08.ringbridge;

import android.view.KeyEvent;

import java.util.Locale;

/**
 * What a key from the ring counts as. Which key a gesture sends depends on the ring's firmware, so the
 * user can change it; the names are stored, don't rename them.
 */
enum RingInput {
    TAP("1 tap", null),
    TAP2("2 taps", "tap2"),
    TAP3("3 taps", "tap3"),
    TAP4("4 taps", "tap4"),
    SLIDE_UP("Slide up", null),
    SLIDE_DOWN("Slide down", null),
    IGNORE("Ignore", null);

    final String label;
    /** A gesture the ring has already counted itself; null = the app's recognizer works it out. */
    final String gesture;

    RingInput(String label, String gesture) {
        this.label = label;
        this.gesture = gesture;
    }

    static RingInput parse(String name, RingInput fallback) {
        if (name == null) return fallback;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    /**
     * Covers the stock firmware and the custom one that counts taps. That one exists with two key lists:
     * Left, Right and Stop for 2 taps, 3 taps and "moved", or (powerList) Stop, Mute and Power.
     */
    static RingInput defaultFor(int keyCode, boolean powerList) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_SPACE:
                return TAP;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return TAP2;
            case KeyEvent.KEYCODE_MEDIA_STOP:
                return powerList ? TAP2 : IGNORE;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
                return TAP3;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_PAGE_UP:
                return SLIDE_UP;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                return SLIDE_DOWN;
            default:
                return IGNORE;
        }
    }

    /** Name for the list; keys without one here get Android's own, tidied up. */
    static String keyName(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: return "Play/pause";
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: return "Previous track";
            case KeyEvent.KEYCODE_MEDIA_NEXT: return "Next track";
            case KeyEvent.KEYCODE_MEDIA_STOP: return "Stop";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "Left";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "Right";
            case KeyEvent.KEYCODE_DPAD_UP: return "Up";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "Down";
            case KeyEvent.KEYCODE_VOLUME_UP: return "Volume up";
            case KeyEvent.KEYCODE_VOLUME_DOWN: return "Volume down";
            case KeyEvent.KEYCODE_VOLUME_MUTE: return "Mute";
            default: break;
        }
        String s = KeyEvent.keyCodeToString(keyCode).replace("KEYCODE_", "");
        if (s.startsWith("MEDIA_")) s = s.substring(6);
        if (s.startsWith("DPAD_")) s = s.substring(5);
        s = s.replace('_', ' ').toLowerCase(Locale.ROOT);
        return s.isEmpty() ? "Key " + keyCode : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
