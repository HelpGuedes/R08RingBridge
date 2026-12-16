package com.r08.ringbridge;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The whole screen: a view over BridgeCore and HidPeripheral. Top to bottom: the ring-phone-glasses
 * link with the one thing to fix, details, ring touch mode, gestures, test keys, locked phone, setup,
 * timing, event log. Setup moves to the top, open, while a step is missing.
 */
public class MainActivity extends Activity {

    /** Same order as GestureRecognizer.GESTURES. */
    private static final String[] GESTURE_LABELS = {
            "Slide up", "Slide down", "1 tap", "2 taps", "3 taps", "4 taps",
            "Tap, then slide up", "Tap, then slide down", "Slide up, then tap", "Slide down, then tap"
    };

    private static final String[] STATUS_LABELS = {
            "Bluetooth permission", "Ring service (Accessibility)", "Background service", "Locked-phone mode",
            "Ring touch mode", "Glasses link", "Ready to send", "Last ring key", "Last gesture",
            "Last gap, tap to slide", "Last gap, slide to tap"
    };

    private static final int[] RING_MODES = {RingConfigurator.MODE_MUSIC, RingConfigurator.MODE_EBOOK};
    private static final int MEDIA_HINT_ID = 1000;

    private BridgeCore core;
    private LinearLayout root;

    private TextView headline;
    private TextView subline;
    private Button fix;
    private LinkView links;
    private int seenGestures;

    private Fold details;
    private View detailsSection;
    private final TextView[] statusValues = new TextView[STATUS_LABELS.length];

    private Fold ringFold;
    private Button modeField;
    private Button modeSwitch;
    private Button modeCheck;
    private TextView modeHelp;
    private TextView modeResult;
    private int chosenMode = -1; // picked in the dropdown but not necessarily on the ring yet

    private Fold mediaFold;
    private View lockedSection;

    private Fold setup;
    private View setupSection;
    private final TextView[] stepMarks = new TextView[4];
    private final ImageView[] stepChecks = new ImageView[4];
    private final View[] stepRows = new View[4];
    private final String[] stepTitles = new String[4];
    private Boolean setupPlacedComplete;

    private Fold timing;
    private final List<Runnable> saveFields = new ArrayList<>();

    private TextView eventLog;

    private final InputManager.InputDeviceListener inputDevices = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { refresh(); }
        @Override public void onInputDeviceRemoved(int id) { refresh(); }
        @Override public void onInputDeviceChanged(int id) { refresh(); }
    };

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        core = BridgeCore.get(this);
        seenGestures = core.gestureCount;

        ScrollView scroll = new ScrollView(this);
        root = Ui.column(this);
        root.setPadding(dp(20), dp(24), dp(20), dp(40));
        root.setFocusableInTouchMode(true); // keeps the keyboard closed until a field is tapped
        scroll.addView(root);
        setContentView(scroll);

        buildHeader();
        buildDetails();
        buildRingMode();
        buildGestures();
        buildTest();
        buildLocked();
        buildSetup();
        buildTiming();
        buildLog();

        if (state != null) {
            chosenMode = state.getInt("mode", -1);
            details.setOpen(state.getBoolean("details"), false);
            ringFold.setOpen(state.getBoolean("ring"), false);
            mediaFold.setOpen(state.getBoolean("media"), false);
            timing.setOpen(state.getBoolean("timing"), false);
        }

        core.setUiListener(this::refresh);
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("mode", chosenMode);
        out.putBoolean("details", details.isOpen());
        out.putBoolean("ring", ringFold.isOpen());
        out.putBoolean("media", mediaFold.isOpen());
        out.putBoolean("timing", timing.isOpen());
    }

    @Override
    protected void onResume() {
        super.onResume();
        getSystemService(InputManager.class)
                .registerInputDeviceListener(inputDevices, new Handler(Looper.getMainLooper()));
        refresh();
        placeSetup();
    }

    @Override
    protected void onPause() {
        for (Runnable save : saveFields) save.run();
        getSystemService(InputManager.class).unregisterInputDeviceListener(inputDevices);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        core.setUiListener(null);
        super.onDestroy();
    }

    // ------------------------------------------------------------------ header

    private void buildHeader() {
        headline = Ui.text(this, "", Ui.TITLE, R.color.text_primary);
        headline.setTypeface(Ui.MEDIUM);
        headline.setAccessibilityHeading(true);
        root.addView(headline);
        subline = Ui.text(this, "", Ui.BODY, R.color.text_secondary);
        root.addView(subline, Ui.below(this, 4));
        links = new LinkView(this);
        root.addView(links, Ui.below(this, 24));
        fix = Ui.button(this, "", true, null);
        root.addView(fix, Ui.below(this, 16));
        View gap = new View(this);
        root.addView(gap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16)));
    }

    /** Headline, explanation and at most one button: the first thing in the chain that needs attention. */
    private void refreshHeader() {
        String glasses = core.hid.state;
        boolean ready = core.hid.isReady();
        boolean ring = ringConnected();
        boolean bridge = bridgeRunning();

        if (!hasBluetooth()) {
            head("Bluetooth permission is missing", "The bridge can't reach the ring or the glasses without it",
                    "Grant permission", v -> requestBluetooth());
        } else if (!core.accessibilityConnected) {
            head(accessibilityEnabled() ? "The ring service isn't running" : "The ring service is off",
                    accessibilityEnabled() ? "It starts by itself. If this stays, turn it off and on in Accessibility"
                            : "Turn on R08 Ring Bridge in Accessibility so it can read the ring",
                    "Open Accessibility settings", v -> openAccessibility());
        } else if (!bluetoothOn()) {
            head("Bluetooth is off", "The bridge needs it for the ring and the glasses",
                    "Open Bluetooth settings", v -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        } else if (!bridge) {
            head("The bridge is stopped", "Start it to connect to the glasses",
                    "Start bridge", v -> startBridge());
        } else if (core.ringConfigBusy()) {
            head("Talking to the ring", "This can take up to 40 seconds. The link drops and comes back on the way", null, null);
        } else if (core.ringInOtherMode()) {
            head("Ring is in " + RingConfigurator.modeName(core.ringMode) + " mode",
                    "The glasses need Music mode. Turn the e-reader's Bluetooth off first",
                    "Switch to Music", v -> {
                        chosenMode = RingConfigurator.MODE_MUSIC;
                        switchMode();
                    });
        } else if (!ring) {
            head("Ring is not connected", "Wake it with a tap, or connect it in Bluetooth settings",
                    "Open Bluetooth settings", v -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        } else if (!ready) {
            head("Waiting for the glasses", sentence(glasses), null, null);
        } else {
            head("Ring controls the glasses", lastGestureText(), null, null);
        }

        int ringLink = !core.accessibilityConnected || !ring || core.ringInOtherMode() ? LinkView.BROKEN
                : core.ringConfigBusy() ? LinkView.UNKNOWN : LinkView.LIVE;
        String ringText = !ring ? "Not connected" : core.ringConfigBusy() ? "Working"
                : core.ringMode >= 0 && (core.ringInOtherMode() || core.ringMode == RingConfigurator.MODE_MUSIC)
                ? RingConfigurator.modeName(core.ringMode) : "Connected";
        links.set(ringLink, ringText, bridge ? "Bridge on" : "Bridge off",
                ready ? LinkView.LIVE : bridge ? LinkView.UNKNOWN : LinkView.BROKEN, glassesText(glasses, ready));

        if (core.gestureCount != seenGestures) {
            seenGestures = core.gestureCount;
            if (ready && !core.lastGesture.endsWith("-> " + Action.NONE.label)) links.pulse();
        }
        details.setSummary(fix.getVisibility() == View.VISIBLE ? "Needs attention" : ready ? "All working" : "Waiting",
                fix.getVisibility() == View.VISIBLE ? R.color.warning : R.color.text_secondary);
    }

    private void head(String title, String text, String action, View.OnClickListener l) {
        setText(headline, title);
        setText(subline, text);
        fix.setVisibility(action == null ? View.GONE : View.VISIBLE);
        if (action != null) {
            setText(fix, action);
            fix.setOnClickListener(l);
        }
    }

    private String lastGestureText() {
        String[] parts = core.lastGesture.split(" -> ", 2);
        if (parts.length < 2) return "Make a gesture on the ring to try it";
        String sent = parts[1].equals(Action.NONE.label) ? "nothing assigned" : "sent " + parts[1];
        return "Last gesture: " + gestureLabel(parts[0]).toLowerCase(Locale.ROOT) + ", " + sent;
    }

    private String lastGestureDetail() {
        String[] parts = core.lastGesture.split(" -> ", 2);
        return parts.length < 2 ? "None yet" : gestureLabel(parts[0]) + ": " + parts[1];
    }

    private static String glassesText(String state, boolean ready) {
        if (ready) return "Ready";
        if (state.startsWith("connected")) return "Connected";
        if (state.startsWith("advertising as") || state.startsWith("starting") || state.startsWith("disconnected")
                || state.startsWith("glasses unsubscribed")) return "Waiting";
        return "Not linked";
    }

    /** True when Android has an input device whose name matches the ring filter (the same test as for its keys). */
    private boolean ringConnected() {
        String filter = core.ringFilter().trim().toLowerCase(Locale.ROOT);
        if (filter.isEmpty()) return false;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && d.getName() != null && d.getName().toLowerCase(Locale.ROOT).contains(filter)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ details

    private void buildDetails() {
        details = new Fold(this, "Status", false);
        for (int i = 0; i < STATUS_LABELS.length; i++) {
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.TOP);
            row.setPadding(0, dp(6), 0, dp(6));
            row.addView(Ui.text(this, STATUS_LABELS[i], Ui.SMALL, R.color.text_secondary),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            statusValues[i] = Ui.text(this, "", Ui.SMALL, R.color.text_primary);
            statusValues[i].setGravity(Gravity.END);
            LinearLayout.LayoutParams p = Ui.share(this, 16);
            p.weight = 1.3f;
            row.addView(statusValues[i], p);
            details.body.addView(row);
        }
        detailsSection = section(details);
        root.addView(detailsSection);
    }

    private void refreshDetails() {
        String[] v = {
                hasBluetooth() ? "Granted" : "Missing",
                core.accessibilityConnected ? "On" : "Off",
                core.serviceRunning ? "Running" : "Not running",
                sentence(core.lockedModeState()),
                core.ringModeText(),
                sentence(core.hid.state),
                core.hid.isReady() ? "Yes" : "No",
                "-".equals(core.lastKey) ? "None yet" : core.lastKey,
                lastGestureDetail(),
                gap(core.lastTapToSlideMs()),
                gap(core.lastSlideToTapMs())
        };
        for (int i = 0; i < v.length; i++) setText(statusValues[i], v[i]);
    }

    // ------------------------------------------------------------------ ring touch mode

    private void buildRingMode() {
        ringFold = new Fold(this, "Ring touch mode", false);
        modeField = Ui.button(this, "", false, v -> pickMode());
        modeField.setTypeface(Typeface.DEFAULT);
        modeField.setTextSize(Ui.BODY);
        modeField.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        android.graphics.drawable.Drawable arrow = getDrawable(R.drawable.ic_chevron_down);
        modeField.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, arrow, null);
        ringFold.body.addView(modeField, Ui.below(this, 0));

        modeHelp = Ui.text(this, "", Ui.SMALL, R.color.text_secondary);
        ringFold.body.addView(modeHelp, Ui.below(this, 8));

        LinearLayout buttons = Ui.row(this);
        modeSwitch = Ui.button(this, "Switch ring", false, v -> switchMode());
        modeCheck = Ui.button(this, "Check mode", false, v -> {
            if (!hasBluetooth()) { requestBluetooth(); return; }
            chosenMode = -1; // follow what the ring reports
            core.readRingMode();
        });
        buttons.addView(modeSwitch, Ui.share(this, 0));
        buttons.addView(modeCheck, Ui.share(this, 8));
        ringFold.body.addView(buttons, Ui.below(this, 16));

        modeResult = Ui.text(this, "", Ui.SMALL, R.color.text_primary);
        modeResult.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ringFold.body.addView(modeResult, Ui.below(this, 12));
        root.addView(section(ringFold));
    }

    private void pickMode() {
        PopupMenu menu = new PopupMenu(this, modeField);
        for (int mode : RING_MODES) {
            menu.getMenu().add(1, mode, Menu.NONE, modeLabel(mode));
        }
        menu.getMenu().setGroupCheckable(1, true, true);
        menu.getMenu().findItem(shownMode()).setChecked(true);
        menu.setOnMenuItemClickListener(item -> {
            chosenMode = item.getItemId();
            refreshRingMode();
            return true;
        });
        menu.show();
    }

    private void switchMode() {
        if (!hasBluetooth()) { requestBluetooth(); return; }
        core.setRingMode(shownMode());
    }

    /** The mode in the dropdown: the user's pick, else the ring's own mode, else Music. */
    private int shownMode() {
        if (chosenMode >= 0) return chosenMode;
        for (int mode : RING_MODES) if (mode == core.ringMode) return mode;
        return RingConfigurator.MODE_MUSIC;
    }

    private static String modeLabel(int mode) {
        return mode == RingConfigurator.MODE_EBOOK ? "E-book, for the e-reader" : "Music, for the glasses";
    }

    private void refreshRingMode() {
        boolean busy = core.ringConfigBusy();
        int mode = shownMode();
        setText(modeField, modeLabel(mode));
        setText(modeHelp, mode == RingConfigurator.MODE_EBOOK
                ? "Slides turn pages on the e-reader. The glasses get nothing until you switch back to Music. "
                + "If the e-reader can't connect to the ring, turn this phone's Bluetooth off."
                : "Taps and slides control the glasses. Coming back from the e-reader, turn its Bluetooth off "
                + "before you switch.");
        setText(modeSwitch, busy ? "Working" : "Switch ring");
        for (Button b : new Button[]{modeField, modeSwitch, modeCheck}) {
            b.setEnabled(!busy);
            b.setAlpha(busy ? 0.5f : 1f);
        }
        setText(modeResult, sentence(core.ringMessage));
        modeResult.setVisibility(core.ringMessage.isEmpty() ? View.GONE : View.VISIBLE);
        ringFold.setSummary(busy ? "Working" : core.ringMode < 0 ? "Not checked"
                        : RingConfigurator.modeName(core.ringMode),
                core.ringInOtherMode() ? R.color.warning : R.color.text_secondary);
    }

    // ------------------------------------------------------------------ gestures

    private void buildGestures() {
        LinearLayout box = Ui.column(this);
        LinearLayout title = Ui.row(this);
        title.setMinimumHeight(dp(56));
        title.addView(Ui.heading(this, "Gestures"));
        TextView sends = Ui.text(this, "Sends to the glasses", Ui.SMALL, R.color.text_secondary);
        sends.setGravity(Gravity.END);
        title.addView(sends, Ui.share(this, 16));
        box.addView(title);
        for (int i = 0; i < GestureRecognizer.GESTURES.length; i++) {
            box.addView(gestureRow(GESTURE_LABELS[i], GestureRecognizer.GESTURES[i]));
        }
        box.setPadding(0, 0, 0, dp(12));
        root.addView(section(box));
    }

    private View gestureRow(String label, String gesture) {
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(dp(48));
        row.setPadding(0, dp(8), 0, dp(8));
        row.setBackgroundResource(R.drawable.row);
        row.addView(new GestureMark(this, gesture));
        row.addView(Ui.text(this, label, Ui.BODY, R.color.text_primary)); // as wide as it needs; the action gets the rest
        TextView value = Ui.text(this, "", Ui.BODY, R.color.text_secondary);
        value.setGravity(Gravity.END);
        row.addView(value, Ui.share(this, 12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(20), dp(20));
        cp.setMarginStart(dp(8));
        row.addView(Ui.icon(this, R.drawable.ic_chevron_down, R.color.text_muted), cp);
        showAction(value, core.actionFor(gesture));
        row.setOnClickListener(v -> pickAction(value, gesture));
        return row;
    }

    private void showAction(TextView value, Action a) {
        value.setText(a.label);
        value.setTextColor(getColor(a == Action.NONE ? R.color.text_muted : R.color.text_primary));
    }

    private void pickAction(TextView value, String gesture) {
        PopupMenu popup = new PopupMenu(this, value, Gravity.END);
        Menu menu = popup.getMenu();
        menu.setGroupDividerEnabled(true);
        boolean hinted = false;
        for (Action a : Action.values()) {
            boolean media = isMedia(a);
            if (media && !hinted) {
                menu.add(2, MEDIA_HINT_ID, Menu.NONE, "Media keys need a PC input map");
                hinted = true;
            }
            menu.add(media ? 2 : 1, a.ordinal(), Menu.NONE, a.label);
        }
        menu.setGroupCheckable(1, true, true);
        menu.setGroupCheckable(2, true, true);
        MenuItem hint = menu.findItem(MEDIA_HINT_ID);
        hint.setCheckable(false);
        hint.setEnabled(false);
        menu.findItem(core.actionFor(gesture).ordinal()).setChecked(true);
        popup.setOnMenuItemClickListener(item -> {
            Action a = Action.values()[item.getItemId()];
            core.setAction(gesture, a);
            showAction(value, a);
            return true;
        });
        popup.show();
    }

    private static boolean isMedia(Action a) {
        return a.name().startsWith("MEDIA_");
    }

    // ------------------------------------------------------------------ test keys

    private void buildTest() {
        LinearLayout box = Ui.column(this);
        TextView title = Ui.heading(this, "Test the glasses");
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setMinHeight(dp(56));
        box.addView(title);

        LinearLayout top = Ui.row(this);
        top.addView(testButton("Back", Action.BACK), Ui.share(this, 0));
        top.addView(arrowButton(R.drawable.ic_arrow_up, Action.UP), Ui.share(this, 8));
        top.addView(new Space(this), Ui.share(this, 8));
        box.addView(top);
        LinearLayout middle = Ui.row(this);
        middle.addView(arrowButton(R.drawable.ic_arrow_left, Action.LEFT), Ui.share(this, 0));
        middle.addView(testButton("Single press", Action.SINGLE), Ui.share(this, 8));
        middle.addView(arrowButton(R.drawable.ic_arrow_right, Action.RIGHT), Ui.share(this, 8));
        box.addView(middle, Ui.below(this, 8));
        LinearLayout bottom = Ui.row(this);
        bottom.addView(new Space(this), Ui.share(this, 0));
        bottom.addView(arrowButton(R.drawable.ic_arrow_down, Action.DOWN), Ui.share(this, 8));
        bottom.addView(new Space(this), Ui.share(this, 8));
        box.addView(bottom, Ui.below(this, 8));

        mediaFold = new Fold(this, "Media keys", true);
        mediaFold.setSummary("Need a PC input map", R.color.text_secondary);
        LinearLayout m1 = Ui.row(this);
        m1.addView(testButton("Previous", Action.MEDIA_PREV), Ui.share(this, 0));
        m1.addView(testButton("Play/pause", Action.MEDIA_PLAY_PAUSE), Ui.share(this, 8));
        m1.addView(testButton("Next", Action.MEDIA_NEXT), Ui.share(this, 8));
        mediaFold.body.addView(m1);
        LinearLayout m2 = Ui.row(this);
        m2.addView(testButton("Vol down", Action.MEDIA_VOL_DOWN), Ui.share(this, 0));
        m2.addView(testButton("Mute", Action.MEDIA_MUTE), Ui.share(this, 8));
        m2.addView(testButton("Vol up", Action.MEDIA_VOL_UP), Ui.share(this, 8));
        mediaFold.body.addView(m2, Ui.below(this, 8));
        box.addView(mediaFold, Ui.below(this, 8));
        box.setPadding(0, 0, 0, dp(12));
        root.addView(section(box));
    }

    private Button testButton(String text, Action action) {
        return Ui.button(this, text, false, v -> test(action));
    }

    private ImageButton arrowButton(int icon, Action action) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setBackgroundResource(R.drawable.btn_secondary);
        b.setStateListAnimator(null);
        b.setMinimumHeight(dp(48));
        b.setContentDescription(action.label);
        b.setOnClickListener(v -> test(action));
        return b;
    }

    private void test(Action action) {
        if (!core.hid.isReady()) {
            Toast.makeText(this, "The glasses aren't connected yet", Toast.LENGTH_SHORT).show();
        }
        core.perform(action);
    }

    // ------------------------------------------------------------------ locked phone

    private void buildLocked() {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, dp(16), 0, dp(16));
        row.setBackgroundResource(R.drawable.row);
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.heading(this, "Work while the phone is locked"));
        texts.addView(Ui.text(this, "The ring always controls the glasses. While the screen is off, the glasses' own "
                + "music controls (next, pause) don't work until you unlock the phone.", Ui.SMALL,
                R.color.text_secondary), Ui.below(this, 4));
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch s = new Switch(this);
        s.setContentDescription("Work while the phone is locked");
        s.setChecked(core.screenOffMode());
        s.setSaveEnabled(false); // the stored setting is the only source
        s.setOnCheckedChangeListener((b, on) -> core.setScreenOffMode(on));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMarginStart(dp(16));
        row.addView(s, p);
        row.setOnClickListener(v -> s.toggle());
        lockedSection = section(row);
        root.addView(lockedSection);
    }

    // ------------------------------------------------------------------ setup

    private void buildSetup() {
        setup = new Fold(this, "Setup", false);
        step(0, "Bluetooth permission", "Lets the bridge reach the ring and the glasses", v -> requestBluetooth());
        step(1, "Ring service", "Turn on R08 Ring Bridge in Accessibility", v -> openAccessibility());
        step(2, "Bridge", "Tap to start or restart it", v -> startBridge());
        step(3, "Battery", "Set R08 Ring Bridge to Unrestricted, so it keeps working while locked",
                v -> startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        setup.body.addView(Ui.text(this, "Pair the ring with this phone in Android's Bluetooth settings. Then, in "
                + "MemoMind, open Memo Lab, Third-party devices, remove the ring if it's there and pair this phone.",
                Ui.SMALL, R.color.text_secondary), Ui.below(this, 8));
        setupSection = section(setup);
        root.addView(setupSection);
    }

    private void step(int i, String title, String text, View.OnClickListener l) {
        stepTitles[i] = title;
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(dp(56));
        row.setPadding(0, dp(8), 0, dp(8));
        row.setBackgroundResource(R.drawable.row);
        stepMarks[i] = Ui.text(this, String.valueOf(i + 1), Ui.BODY, R.color.warning);
        stepMarks[i].setTypeface(Ui.MEDIUM);
        stepMarks[i].setGravity(Gravity.CENTER);
        row.addView(stepMarks[i], new LinearLayout.LayoutParams(dp(20), ViewGroup.LayoutParams.WRAP_CONTENT));
        stepChecks[i] = Ui.icon(this, R.drawable.ic_check, R.color.live);
        row.addView(stepChecks[i], new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.text(this, title, Ui.BODY, R.color.text_primary));
        texts.addView(Ui.text(this, text, Ui.SMALL, R.color.text_secondary));
        row.addView(texts, Ui.share(this, 16));
        row.setOnClickListener(l);
        stepRows[i] = row;
        setup.body.addView(row);
    }

    private boolean[] stepsDone() {
        return new boolean[]{
                hasBluetooth(),
                core.accessibilityConnected,
                bridgeRunning(),
                batteryUnrestricted()
        };
    }

    private void refreshSetup() {
        boolean[] done = stepsDone();
        int count = 0;
        for (int i = 0; i < done.length; i++) {
            if (done[i]) count++;
            stepChecks[i].setVisibility(done[i] ? View.VISIBLE : View.GONE);
            stepMarks[i].setVisibility(done[i] ? View.GONE : View.VISIBLE);
            stepRows[i].setContentDescription(stepTitles[i] + (done[i] ? ", done" : ", not done"));
        }
        setup.setSummary(count + " of " + done.length + " done",
                count == done.length ? R.color.text_secondary : R.color.warning);
    }

    /**
     * While a step is missing, setup sits open under the status; once done it folds away lower down.
     * Looks only at what the user has to set, not at services that are still starting. Called on resume,
     * so nothing moves while the user is looking at the screen.
     */
    private void placeSetup() {
        boolean complete = hasBluetooth() && accessibilityEnabled() && batteryUnrestricted();
        if (setupPlacedComplete != null && setupPlacedComplete == complete) return;
        setupPlacedComplete = complete;
        root.removeView(setupSection);
        root.addView(setupSection, root.indexOfChild(complete ? lockedSection : detailsSection) + 1);
        setup.setOpen(!complete, false);
    }

    // ------------------------------------------------------------------ timing and ring name

    private void buildTiming() {
        timing = new Fold(this, "Timing and ring name", false);
        numberSetting("Tap window, ms", "Longest gap between the taps of one multi-tap", "window_ms", 350);
        numberSetting("Combo buffer, ms", "How long a tap waits for a slide, and a slide for a tap", "combo_ms", 500);
        textSetting("Ring name contains", "Only keys from a device with this in its name are used",
                "ring_filter", "R08");
        root.addView(section(timing));
    }

    private void numberSetting(String label, String help, String key, int def) {
        EditText e = field(label, help, InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(core.prefs.getInt(key, def)));
        saveOn(e, () -> {
            int old = core.prefs.getInt(key, def);
            int value = old;
            try {
                value = Math.max(50, Math.min(10000, Integer.parseInt(e.getText().toString().trim())));
            } catch (NumberFormatException ignored) {
            }
            if (value != old) core.prefs.edit().putInt(key, value).apply();
            setText(e, String.valueOf(value));
        });
    }

    private void textSetting(String label, String help, String key, String def) {
        EditText e = field(label, help, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setText(core.prefs.getString(key, def));
        saveOn(e, () -> {
            String old = core.prefs.getString(key, def);
            String value = e.getText().toString().trim();
            if (value.isEmpty()) value = old; // an empty name would match no ring
            if (!value.equals(old)) core.prefs.edit().putString(key, value).apply();
            setText(e, value);
        });
    }

    private EditText field(String label, String help, int type) {
        TextView l = Ui.text(this, label, Ui.BODY, R.color.text_primary);
        timing.body.addView(l, Ui.below(this, timing.body.getChildCount() == 0 ? 0 : 20));
        timing.body.addView(Ui.text(this, help, Ui.SMALL, R.color.text_secondary));
        EditText e = new EditText(this);
        e.setId(View.generateViewId());
        e.setSaveEnabled(false);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setTextSize(Ui.BODY);
        e.setTextColor(getColor(R.color.text_primary));
        e.setBackgroundResource(R.drawable.btn_secondary);
        e.setPadding(dp(12), 0, dp(12), 0);
        e.setMinHeight(dp(48));
        l.setLabelFor(e.getId());
        timing.body.addView(e, Ui.below(this, 8));
        return e;
    }

    /** Saves when the field loses focus, on the keyboard's Done, and when the app goes to the background. */
    private void saveOn(EditText e, Runnable save) {
        Runnable saveAndShow = () -> {
            save.run();
            refreshTiming();
        };
        saveFields.add(saveAndShow);
        e.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) saveAndShow.run();
        });
        e.setOnEditorActionListener((v, actionId, event) -> {
            saveAndShow.run();
            return false; // let the keyboard close
        });
    }

    private void refreshTiming() {
        timing.setSummary(core.windowMs() + " / " + core.comboMs() + " ms, " + core.ringFilter(),
                R.color.text_secondary);
    }

    // ------------------------------------------------------------------ event log

    private void buildLog() {
        LinearLayout box = Ui.column(this);
        LinearLayout title = Ui.row(this);
        title.setMinimumHeight(dp(64));
        title.addView(Ui.heading(this, "Event log"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        title.addView(Ui.button(this, "Copy", false, v -> copyLog()));
        box.addView(title);
        box.addView(Ui.text(this, "Newest first. To check the locked phone: lock it, use the ring, unlock, and see "
                + "whether the keys arrived and were sent.", Ui.SMALL, R.color.text_secondary));
        eventLog = Ui.text(this, "", Ui.MONO, R.color.text_secondary);
        eventLog.setTypeface(Typeface.MONOSPACE);
        eventLog.setLineSpacing(0, 1.25f);
        eventLog.setTextIsSelectable(true);
        box.addView(eventLog, Ui.below(this, 12));
        root.addView(section(box));
    }

    private void copyLog() {
        getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("R08 Ring Bridge log", core.eventLog()));
        if (Build.VERSION.SDK_INT < 33) { // newer versions show their own confirmation
            Toast.makeText(this, "Log copied", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ refresh

    private void refresh() {
        refreshHeader();
        refreshDetails();
        refreshRingMode();
        refreshSetup();
        refreshTiming();
        // Leave the log alone while text in it is selected, or the selection would be lost.
        if (!eventLog.hasSelection()) setText(eventLog, core.eventLog());
    }

    private static void setText(TextView t, String s) {
        if (!s.contentEquals(t.getText())) t.setText(s);
    }

    private static String sentence(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String gap(long ms) {
        return ms < 0 ? "None yet" : ms + " ms";
    }

    private static String gestureLabel(String id) {
        for (int i = 0; i < GestureRecognizer.GESTURES.length; i++) {
            if (GestureRecognizer.GESTURES[i].equals(id)) return GESTURE_LABELS[i];
        }
        return id;
    }

    // ------------------------------------------------------------------ permissions and services

    private boolean hasBluetooth() {
        return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestBluetooth() {
        requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (hasBluetooth()) {
            core.startHid();
            BridgeService.start(this);
        }
        refresh();
    }

    /** Switched on in Android's settings; the service itself may still be starting. */
    private boolean accessibilityEnabled() {
        String on = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return on != null && on.contains(getPackageName() + "/");
    }

    private boolean batteryUnrestricted() {
        return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
    }

    private boolean bluetoothOn() {
        BluetoothManager bm = getSystemService(BluetoothManager.class);
        return bm != null && bm.getAdapter() != null && bm.getAdapter().isEnabled();
    }

    /** The HID side keeps "Bluetooth is off" after Bluetooth comes back, until the bridge is started again. */
    private boolean bridgeRunning() {
        String state = core.hid.state;
        return core.serviceRunning && !"stopped".equals(state) && !"Bluetooth is off".equals(state);
    }

    private void openAccessibility() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void startBridge() {
        if (!hasBluetooth()) { requestBluetooth(); return; }
        core.hid.stop();
        core.startHid();
        BridgeService.start(this);
    }

    // ------------------------------------------------------------------ layout

    private int dp(int v) {
        return Ui.dp(this, v);
    }

    /** A part of the screen, separated from the one above by a hairline. */
    private View section(View content) {
        LinearLayout s = Ui.column(this);
        View line = new View(this);
        line.setBackgroundColor(getColor(R.color.hairline));
        s.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        s.addView(content);
        s.setLayoutParams(Ui.below(this, 0));
        return s;
    }
}
