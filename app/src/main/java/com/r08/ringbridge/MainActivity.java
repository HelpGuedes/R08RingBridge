package com.r08.ringbridge;

import android.app.Activity;
import android.bluetooth.BluetoothManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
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
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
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
 * The whole app screen: a view over BridgeCore and HidPeripheral, in three tabs.
 * Home: the dot display, the one thing to fix, glasses or e-reader, ring touch mode, locked phone, E-ink.
 * Gestures: what each gesture sends, which ring key counts as which gesture, and timing.
 * Setup: the setup steps, test keys, ring name, status details, event log.
 * On an e-reader the parts that belong to the bridge and the glasses are left out.
 */
public class MainActivity extends Activity {

    /** Same order as GestureRecognizer.GESTURES. */
    private static final String[] GESTURE_LABELS = {
            "Slide up", "Slide down", "1 tap", "2 taps", "3 taps", "4 taps",
            "Tap, then slide up", "Tap, then slide down", "Slide up, then tap", "Slide down, then tap"
    };

    private static final String[] STATUS_LABELS = {
            "Bluetooth permission", "Paired ring", "Ring service (Accessibility)", "Background service", "Locked-phone mode",
            "Ring touch mode", "Glasses link", "Ready to send", "Last ring key", "Last gesture",
            "Last gap, tap to slide", "Last gap, slide to tap",
            "Ring movement", "Ring has a power key"
    };

    private static final int[] RING_MODES = {RingConfigurator.MODE_MUSIC, RingConfigurator.MODE_EBOOK};
    private static final int MEDIA_HINT_ID = 1000;
    private static final int SEARCH_AFTER_PERMISSION = 2;

    private static final String[] TABS = {"Home", "Gestures", "Setup"};
    private static final int HOME = 0;
    private static final int GESTURES = 1;
    private static final int SETUP = 2;

    private BridgeCore core;
    private boolean reader; // what this screen was built for; changing it rebuilds the screen
    private final LinearLayout[] pages = new LinearLayout[3];
    private final ScrollView[] scrolls = new ScrollView[3];
    private final DotIcon[] tabIcons = new DotIcon[3];
    private final TextView[] tabLabels = new TextView[3];
    private final View[] tabs = new View[3];
    private int tab = HOME;

    private TextView headline;
    private TextView subline;
    private Button fix;
    private DotDisplay display;
    private int seenGestures;

    private Fold details;
    private final View[] statusRows = new View[STATUS_LABELS.length];
    private final TextView[] statusValues = new TextView[STATUS_LABELS.length];

    private Fold ringFold;
    private Button modeField;
    private Button modeSwitch;
    private Button modeCheck;
    private TextView modeHelp;
    private TextView modeResult;
    private int chosenMode = -1; // picked in the dropdown but not necessarily on the ring yet

    private final GestureMark[] marks = new GestureMark[GESTURE_LABELS.length];
    private Fold mediaFold;

    private Fold setup;
    private static final int STEPS = 5;
    private final TextView[] stepMarks = new TextView[STEPS];
    private final ImageView[] stepChecks = new ImageView[STEPS];
    private final View[] stepRows = new View[STEPS];
    private final String[] stepTitles = new String[STEPS];

    private String pairedRing; // read once per refresh
    private LinearLayout pairBox;
    private LinearLayout pairList;
    private TextView pairText;
    private Button pairSearch;
    private String pairShown = "";
    private Boolean setupWasComplete;

    private TextView motionState;
    private Fold keys;
    private LinearLayout keyList;
    private Button keyAdd;
    private TextView keyHint;
    private String keysShown = "";
    private boolean keyMenuOpen; // don't rebuild the rows under an open menu
    private final Runnable stopLearning = () -> core.learnKey(false);

    private Fold timing;
    private Fold ringName;
    private final List<Runnable> saveFields = new ArrayList<>();

    private TextView eventLog;

    private final InputManager.InputDeviceListener inputDevices = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { refresh(); }
        @Override public void onInputDeviceRemoved(int id) { refresh(); }
        @Override public void onInputDeviceChanged(int id) { refresh(); }
    };

    // ------------------------------------------------------------------ lifecycle

    /** The look follows the app's own setting: the night resources are black, the others are for E-ink. */
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        Ui.eink = BridgeCore.get(base).einkLook();
        Configuration look = new Configuration();
        look.uiMode = (base.getResources().getConfiguration().uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (Ui.eink ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES);
        applyOverrideConfiguration(look);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        core = BridgeCore.get(this);
        reader = core.readerMode();
        if (Build.VERSION.SDK_INT >= 31) {
            getSplashScreen().setSplashScreenTheme(Ui.eink ? R.style.SplashEink : R.style.AppTheme);
        }
        seenGestures = core.gestureCount;

        LinearLayout screen = Ui.column(this);
        FrameLayout content = new FrameLayout(this);
        for (int i = 0; i < pages.length; i++) {
            pages[i] = Ui.column(this);
            pages[i].setPadding(dp(16), dp(16), dp(16), dp(24));
            pages[i].setFocusableInTouchMode(true); // keeps the keyboard closed until a field is tapped
            scrolls[i] = new ScrollView(this);
            scrolls[i].addView(pages[i]);
            if (Ui.eink) scrolls[i].setOverScrollMode(View.OVER_SCROLL_NEVER);
            content.addView(scrolls[i]);
        }
        screen.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (Ui.eink) {
            View line = new View(this);
            line.setBackgroundColor(getColor(R.color.hairline));
            screen.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        }
        screen.addView(buildTabs());
        setContentView(screen);

        buildHeader();
        buildUseFor();
        if (reader) buildPageTurn();
        buildRingMode();
        buildMotion();
        if (!reader) buildLocked();
        buildEink();
        pageTitle(GESTURES, "Gestures");
        buildGestures();
        buildKeys();
        buildTiming();
        pageTitle(SETUP, "Setup");
        buildSetup();
        if (!reader) buildTest();
        buildRingName();
        buildDetails();
        buildLog();

        if (state != null) {
            chosenMode = state.getInt("mode", -1);
            details.setOpen(state.getBoolean("details"), false);
            ringFold.setOpen(state.getBoolean("ring"), false);
            if (mediaFold != null) mediaFold.setOpen(state.getBoolean("media"), false);
            timing.setOpen(state.getBoolean("timing"), false);
            keys.setOpen(state.getBoolean("keys"), false);
            ringName.setOpen(state.getBoolean("name"), false);
            tab = state.getInt("tab", HOME);
        }
        showTab(tab);

        core.setUiListener(this::refresh);
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("mode", chosenMode);
        out.putBoolean("details", details.isOpen());
        out.putBoolean("ring", ringFold.isOpen());
        if (mediaFold != null) out.putBoolean("media", mediaFold.isOpen());
        out.putBoolean("timing", timing.isOpen());
        out.putBoolean("keys", keys.isOpen());
        out.putBoolean("name", ringName.isOpen());
        out.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        getSystemService(InputManager.class)
                .registerInputDeviceListener(inputDevices, new Handler(Looper.getMainLooper()));
        refresh();
        foldSetup();
    }

    @Override
    protected void onPause() {
        for (Runnable save : saveFields) save.run();
        if (!isChangingConfigurations()) core.pairing.stopSearch();
        keyAdd.removeCallbacks(stopLearning);
        if (core.learning) core.learnKey(false);
        getSystemService(InputManager.class).unregisterInputDeviceListener(inputDevices);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        core.setUiListener(null);
        super.onDestroy();
    }

    // ------------------------------------------------------------------ tabs

    private View buildTabs() {
        LinearLayout bar = Ui.row(this);
        String[][] icons = {Dots.TAB_HOME, Dots.TAB_GESTURES, Dots.TAB_SETUP};
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            LinearLayout t = Ui.column(this);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(12), 0, dp(8));
            t.setBackgroundResource(R.drawable.tab);
            tabIcons[i] = new DotIcon(this, icons[i], 3, R.color.text_muted);
            t.addView(tabIcons[i], new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tabLabels[i] = Ui.mono(this, TABS[i], Ui.MONO, R.color.text_muted);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = dp(8);
            t.addView(tabLabels[i], p);
            t.setOnClickListener(v -> showTab(index));
            tabs[i] = t;
            bar.addView(t, Ui.share(this, 0));
        }
        return bar;
    }

    private void showTab(int index) {
        if (index != tab) {
            View focus = getCurrentFocus();
            if (focus != null) {
                focus.clearFocus(); // saves a field that is being edited
                getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
        }
        tab = index;
        for (int i = 0; i < TABS.length; i++) {
            boolean on = i == index;
            scrolls[i].setVisibility(on ? View.VISIBLE : View.GONE);
            tabIcons[i].setColor(on ? R.color.text_primary : R.color.text_muted);
            tabLabels[i].setTextColor(getColor(on ? R.color.text_primary : R.color.text_muted));
            tabs[i].setSelected(on);
        }
    }

    private void pageTitle(int page, String title) {
        TextView t = Ui.heading(this, title);
        t.setTextSize(Ui.TITLE);
        t.setPadding(dp(4), dp(8), 0, dp(4));
        pages[page].addView(t);
    }

    // ------------------------------------------------------------------ home

    private void buildHeader() {
        display = new DotDisplay(this, reader);
        pages[HOME].addView(display, Ui.below(this, 0));
        headline = Ui.heading(this, "");
        headline.setTextSize(18);
        headline.setPadding(dp(4), 0, dp(4), 0);
        pages[HOME].addView(headline, Ui.below(this, 16));
        subline = Ui.text(this, "", Ui.BODY, R.color.text_secondary);
        subline.setPadding(dp(4), 0, dp(4), 0);
        pages[HOME].addView(subline, Ui.below(this, 4));
        fix = Ui.button(this, "", true, null);
        pages[HOME].addView(fix, Ui.below(this, 16));
        View gap = new View(this);
        pages[HOME].addView(gap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
    }

    /** Headline, explanation and at most one button: the first thing in the chain that needs attention. */
    private void refreshHeader() {
        String glasses = core.hid.state;
        boolean ready = reader || core.hid.isReady();
        boolean ring = ringConnected();
        boolean bridge = bridgeRunning();
        String word; // for the dot display, at most 9 letters

        if (!hasBluetooth()) {
            word = "SETUP";
            head("Bluetooth permission is missing", reader ? "The app can't find the ring without it" : "The bridge can't reach the ring or the glasses without it",
                    "Grant permission", v -> requestBluetooth());
        } else if (!bluetoothOn()) {
            word = "BT OFF";
            head("Bluetooth is off", reader ? "The ring connects over Bluetooth" : "The bridge needs it for the ring and the glasses",
                    "Open Bluetooth settings", v -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        } else if (pairedRing == null) {
            word = "NO RING";
            head("No ring is paired", "Pair it in Android's Bluetooth settings. The ring keeps only one pairing, so "
                            + "remove it from other devices first",
                    "Open Bluetooth settings", v -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        } else if (!core.accessibilityConnected) {
            word = "SETUP";
            head(accessibilityEnabled() ? "The ring service isn't running" : "The ring service is off",
                    accessibilityEnabled() ? "It starts by itself. If this stays, turn it off and on in Accessibility"
                            : "Turn on R08 Ring Bridge in Accessibility so it can read the ring",
                    "Open Accessibility settings", v -> openAccessibility());
        } else if (!reader && !bridge) {
            word = "STOPPED";
            head("The bridge is stopped", "Start it to connect to the glasses",
                    "Start bridge", v -> startBridge());
        } else if (core.ringConfigBusy()) {
            word = "WORKING";
            head("Talking to the ring", "This can take up to 40 seconds. The link drops and comes back on the way", null, null);
        } else if (core.ringInOtherMode()) {
            word = core.ringMode == RingConfigurator.MODE_EBOOK ? "E-BOOK" : "NOT MUSIC";
            head("Ring is in " + RingConfigurator.modeName(core.ringMode) + " mode",
                    reader ? "Turning pages needs Music mode"
                            : "The glasses need Music mode. Turn the e-reader's Bluetooth off first",
                    "Switch to Music", v -> {
                        chosenMode = RingConfigurator.MODE_MUSIC;
                        switchMode();
                    });
        } else if (!ring) {
            word = "NO RING";
            head("Ring is not connected", "Wake it with a tap, or connect it in Bluetooth settings",
                    "Open Bluetooth settings", v -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        } else if (!ready) {
            word = "WAITING";
            head("Waiting for the glasses", sentence(glasses), null, null);
        } else {
            word = "READY";
            head(reader ? "Ring turns the pages" : "Ring controls the glasses", lastGestureText(), null, null);
        }

        int ringLink = pairedRing == null || !core.accessibilityConnected || !ring || core.ringInOtherMode() ? DotDisplay.BROKEN
                : core.ringConfigBusy() ? DotDisplay.UNKNOWN : DotDisplay.LIVE;
        String ringText = pairedRing == null ? "Not paired" : !ring ? "Not connected" : core.ringConfigBusy() ? "Working"
                : core.ringMode >= 0 && (core.ringInOtherMode() || core.ringMode == RingConfigurator.MODE_MUSIC)
                ? RingConfigurator.modeName(core.ringMode) : "Connected";
        display.set(ringLink, ringText, bridge ? "Bridge on" : "Bridge off",
                ready ? DotDisplay.LIVE : bridge ? DotDisplay.UNKNOWN : DotDisplay.BROKEN,
                glassesText(glasses, ready), word);

        String last = core.lastGesture.split(" -> ", 2)[0];
        for (int i = 0; i < marks.length; i++) marks[i].setLast(GestureRecognizer.GESTURES[i].equals(last));
        if (core.gestureCount != seenGestures) {
            seenGestures = core.gestureCount;
            display.play(last, ready && !core.lastGesture.endsWith("-> " + Action.NONE.label) /* PageAction.NONE reads the same */);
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
        String sent = parts[1].equals(Action.NONE.label) ? "nothing assigned"
                : reader ? parts[1].toLowerCase(Locale.ROOT) : "sent " + parts[1];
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
        return core.ringConnected();
    }

    // ------------------------------------------------------------------ details

    private void buildDetails() {
        details = new Fold(this, "Status", false);
        for (int i = 0; i < STATUS_LABELS.length; i++) {
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.TOP);
            row.setBaselineAligned(false); // the two typefaces differ, and aligning them cuts off the last line
            row.setPadding(0, dp(6), 0, dp(6));
            row.addView(Ui.text(this, STATUS_LABELS[i], Ui.SMALL, R.color.text_secondary),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            statusValues[i] = Ui.mono(this, "", Ui.MONO, R.color.text_primary);
            statusValues[i].setGravity(Gravity.END);
            LinearLayout.LayoutParams p = Ui.share(this, 16);
            p.weight = 1.3f;
            row.addView(statusValues[i], p);
            details.body.addView(row);
            statusRows[i] = row;
        }
        if (reader) { // background service, locked phone, glasses link, ready to send
            for (int i : new int[]{3, 4, 6, 7}) statusRows[i].setVisibility(View.GONE);
        }
        card(SETUP, details);
    }

    private void refreshDetails() {
        String[] v = {
                hasBluetooth() ? "Granted" : "Missing",
                pairedRing == null ? "None" : pairedRing,
                core.accessibilityConnected ? "On" : "Off",
                core.serviceRunning ? "Running" : "Not running",
                sentence(core.lockedModeState()),
                core.ringModeText(),
                sentence(core.hid.state),
                core.hid.isReady() ? "Yes" : "No",
                "-".equals(core.lastKey) ? "None yet" : core.lastKey,
                lastGestureDetail(),
                gap(core.lastTapToSlideMs()),
                gap(core.lastSlideToTapMs()),
                core.motionText().isEmpty() ? "Not checked" : core.motionText(),
                core.ringHasPowerKey() ? "Yes" : "No"
        };
        for (int i = 0; i < v.length; i++) setText(statusValues[i], v[i]);
    }

    // ------------------------------------------------------------------ ring touch mode

    private void buildRingMode() {
        ringFold = new Fold(this, "Ring touch mode", false);
        modeField = Ui.button(this, "", false, v -> pickMode());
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
        card(HOME, ringFold);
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

    private String modeLabel(int mode) {
        if (reader) return mode == RingConfigurator.MODE_EBOOK ? "E-book, the ring's own mode" : "Music, for this app";
        return mode == RingConfigurator.MODE_EBOOK ? "E-book, for the e-reader" : "Music, for the glasses";
    }

    private void refreshRingMode() {
        boolean busy = core.ringConfigBusy();
        if (core.refusedMode >= 0) {
            if (chosenMode == core.refusedMode) chosenMode = -1; // back to the mode the ring is really in
            core.refusedMode = -1;
        }
        int mode = shownMode();
        setText(modeField, modeLabel(mode));
        if (reader) setText(modeHelp, mode == RingConfigurator.MODE_EBOOK
                ? "The ring moves a pointer instead of sending keys, so this app can't use it. Some custom ring "
                + "firmware only allows Music."
                : "Taps and slides turn the pages. If the ring can't connect, turn off Bluetooth on the phone "
                + "that used it last.");
        else setText(modeHelp, mode == RingConfigurator.MODE_EBOOK
                ? "Slides turn pages on the e-reader. The glasses get nothing until you switch back to Music. "
                + "If the e-reader can't connect to the ring, turn this phone's Bluetooth off. Some custom ring firmware "
                + "only allows Music."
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
        for (int i = 0; i < GestureRecognizer.GESTURES.length; i++) {
            box.addView(gestureRow(i, GESTURE_LABELS[i], GestureRecognizer.GESTURES[i]));
        }
        box.setPadding(0, dp(8), 0, dp(8));
        card(GESTURES, box);
    }

    private View gestureRow(int i, String label, String gesture) {
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(dp(48));
        row.setPadding(0, dp(8), 0, dp(8));
        row.setBackgroundResource(R.drawable.row);
        marks[i] = new GestureMark(this, gesture);
        row.addView(marks[i]);
        TextView name = Ui.text(this, label, Ui.BODY, R.color.text_primary);
        // As wide as it needs, up to just over half of the space, so the action stays readable with large text.
        name.setMaxWidth(dp((getResources().getConfiguration().screenWidthDp - 164) * 55 / 100));
        row.addView(name);
        TextView value = Ui.mono(this, "", Ui.SMALL, R.color.text_secondary);
        value.setGravity(Gravity.END);
        row.addView(value, Ui.share(this, 12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(20), dp(20));
        cp.setMarginStart(dp(8));
        row.addView(Ui.icon(this, R.drawable.ic_chevron_down, R.color.text_muted), cp);
        if (reader) {
            showPageAction(value, core.pageActionFor(gesture));
            row.setOnClickListener(v -> pickPageAction(value, gesture));
        } else {
            showAction(value, core.actionFor(gesture));
            row.setOnClickListener(v -> pickAction(value, gesture));
        }
        return row;
    }

    private void showAction(TextView value, Action a) {
        value.setText(a.label);
        value.setTextColor(getColor(a == Action.NONE ? R.color.text_muted : R.color.text_primary));
    }

    private void showPageAction(TextView value, PageAction a) {
        value.setText(a.label);
        value.setTextColor(getColor(a == PageAction.NONE ? R.color.text_muted : R.color.text_primary));
    }

    private void pickPageAction(TextView value, String gesture) {
        PopupMenu popup = new PopupMenu(this, value, Gravity.END);
        for (PageAction a : PageAction.values()) popup.getMenu().add(1, a.ordinal(), Menu.NONE, a.label);
        popup.getMenu().setGroupCheckable(1, true, true);
        popup.getMenu().findItem(core.pageActionFor(gesture).ordinal()).setChecked(true);
        popup.setOnMenuItemClickListener(item -> {
            PageAction a = PageAction.values()[item.getItemId()];
            core.setPageAction(gesture, a);
            showPageAction(value, a);
            return true;
        });
        popup.show();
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

    // ------------------------------------------------------------------ ring keys

    private void buildKeys() {
        keys = new Fold(this, "Ring keys", false);
        keys.body.addView(Ui.text(this, "Which key the ring sends for a gesture depends on its firmware. Choose what "
                + "each one counts as. \"1 tap\" is counted by the app, so quick taps still become 2, 3 or 4.",
                Ui.SMALL, R.color.text_secondary));
        keyList = Ui.column(this);
        keys.body.addView(keyList, Ui.below(this, 8));
        keyHint = Ui.text(this, "", Ui.SMALL, R.color.text_primary);
        keyHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        keys.body.addView(keyHint, Ui.below(this, 8));
        LinearLayout buttons = Ui.row(this);
        keyAdd = Ui.button(this, "Add a key", false, v -> {
            keyAdd.removeCallbacks(stopLearning);
            core.learnKey(!core.learning);
            if (core.learning) keyAdd.postDelayed(stopLearning, 20000);
        });
        buttons.addView(keyAdd, Ui.share(this, 0));
        buttons.addView(Ui.button(this, "Defaults", false, v -> {
            core.resetRingKeys();
            keysShown = "";
            refreshKeys();
        }), Ui.share(this, 8));
        keys.body.addView(buttons, Ui.below(this, 12));
        keys.body.addView(Ui.text(this, "Power is never in this list: Android handles it before any app. If moving the "
                + "ring turns the screen off, use Silence ring movement on Home.",
                Ui.SMALL, R.color.text_secondary), Ui.below(this, 16));
        card(GESTURES, keys);
    }

    private void refreshKeys() {
        List<Integer> list = core.ringKeys();
        StringBuilder key = new StringBuilder().append(core.lastKeyCode);
        for (int k : list) key.append('|').append(k).append(core.inputFor(k).name());
        if (!keyMenuOpen && !key.toString().equals(keysShown)) {
            keysShown = key.toString();
            keyList.removeAllViews();
            for (int k : list) keyList.addView(keyRow(k));
        }
        keys.setSummary(list.size() + " keys", R.color.text_secondary);
        setText(keyAdd, core.learning ? "Cancel" : "Add a key");
        setText(keyHint, core.learning ? "Make the gesture on the ring now"
                : !core.accessibilityConnected ? "The ring service is off, so only media keys arrive here" : "");
        keyHint.setVisibility(keyHint.getText().length() == 0 ? View.GONE : View.VISIBLE);
        if (core.learnedKey != 0) {
            int learned = core.learnedKey;
            core.learnedKey = 0;
            keyAdd.removeCallbacks(stopLearning);
            View row = keyList.getChildAt(list.indexOf(learned));
            if (row != null) row.post(() -> { if (!isFinishing()) pickInput(row, learned); });
        }
    }

    private View keyRow(int keyCode) {
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(dp(48));
        row.setPadding(0, dp(8), 0, dp(8));
        row.setBackgroundResource(R.drawable.row);
        boolean last = keyCode == core.lastKeyCode;
        DotIcon mark = new DotIcon(this, Dots.TAP, 3, R.color.signal); // the key that arrived last
        mark.setVisibility(last ? View.VISIBLE : View.INVISIBLE);
        row.addView(mark);
        TextView name = Ui.mono(this, RingInput.keyName(keyCode), Ui.BODY, R.color.text_primary);
        row.addView(name, Ui.share(this, 12));
        RingInput input = core.inputFor(keyCode);
        TextView value = Ui.mono(this, input.label, Ui.SMALL,
                input == RingInput.IGNORE ? R.color.text_muted : R.color.text_primary);
        value.setGravity(Gravity.END);
        row.addView(value, Ui.share(this, 12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(20), dp(20));
        cp.setMarginStart(dp(8));
        row.addView(Ui.icon(this, R.drawable.ic_chevron_down, R.color.text_muted), cp);
        row.setContentDescription(RingInput.keyName(keyCode) + " counts as " + input.label
                + (last ? ", last key received" : ""));
        row.setOnClickListener(v -> pickInput(row, keyCode));
        return row;
    }

    private void pickInput(View anchor, int keyCode) {
        PopupMenu popup = new PopupMenu(this, anchor, Gravity.END);
        for (RingInput i : RingInput.values()) popup.getMenu().add(1, i.ordinal(), Menu.NONE, i.label);
        popup.getMenu().setGroupCheckable(1, true, true);
        popup.getMenu().findItem(core.inputFor(keyCode).ordinal()).setChecked(true);
        popup.setOnMenuItemClickListener(item -> {
            core.setInput(keyCode, RingInput.values()[item.getItemId()]);
            return true;
        });
        popup.setOnDismissListener(m -> {
            keyMenuOpen = false;
            refreshKeys();
        });
        keyMenuOpen = true;
        popup.show();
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
        top.addView(arrowButton(Dots.UP, Action.UP), Ui.share(this, 8));
        top.addView(new Space(this), Ui.share(this, 8));
        box.addView(top);
        LinearLayout middle = Ui.row(this);
        middle.addView(arrowButton(Dots.LEFT, Action.LEFT), Ui.share(this, 0));
        middle.addView(testButton("Press", Action.SINGLE), Ui.share(this, 8));
        middle.addView(arrowButton(Dots.RIGHT, Action.RIGHT), Ui.share(this, 8));
        box.addView(middle, Ui.below(this, 8));
        LinearLayout bottom = Ui.row(this);
        bottom.addView(new Space(this), Ui.share(this, 0));
        bottom.addView(arrowButton(Dots.DOWN, Action.DOWN), Ui.share(this, 8));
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
        card(SETUP, box);
    }

    private Button testButton(String text, Action action) {
        return Ui.button(this, text, false, v -> test(action));
    }

    private View arrowButton(String[] arrow, Action action) {
        FrameLayout b = new FrameLayout(this);
        b.setBackgroundResource(R.drawable.btn_secondary);
        b.setMinimumHeight(dp(48));
        b.addView(new DotIcon(this, arrow, 3, R.color.text_primary), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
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

    // ------------------------------------------------------------------ glasses or e-reader, look, locked phone

    private void buildUseFor() {
        choice("Use the ring for", reader
                        ? "Each gesture turns a page on this device. The bridge to the glasses is off."
                        : "Each gesture goes to the glasses through the bridge on this phone.",
                "Glasses", "E-reader", reader, on -> {
                    core.setReaderMode(on);
                    recreate();
                });
    }

    private void buildPageTurn() {
        boolean tap = core.turnByTap();
        choice("Turn pages with", tap ? "A tap near the left or right edge of the screen."
                        : "A swipe across the middle of the screen. Try a tap if your reading app ignores it.",
                "Swipe", "Tap", tap, on -> {
                    core.setTurnByTap(on);
                    recreate();
                });
    }

    private interface Choice {
        void set(boolean second);
    }

    /** Two buttons of which one is chosen. */
    private void choice(String title, String text, String first, String second, boolean isSecond, Choice c) {
        LinearLayout box = Ui.column(this);
        box.setPadding(0, dp(16), 0, dp(16));
        box.addView(Ui.heading(this, title));
        LinearLayout buttons = Ui.row(this);
        Button a = Ui.button(this, first, !isSecond, v -> { if (isSecond) c.set(false); });
        Button b = Ui.button(this, second, isSecond, v -> { if (!isSecond) c.set(true); });
        a.setSelected(!isSecond);
        b.setSelected(isSecond);
        buttons.addView(a, Ui.share(this, 0));
        buttons.addView(b, Ui.share(this, 8));
        box.addView(buttons, Ui.below(this, 12));
        box.addView(Ui.text(this, text, Ui.SMALL, R.color.text_secondary), Ui.below(this, 8));
        card(HOME, box);
    }

    private void buildLocked() {
        switchCard("Work while locked", "The ring always controls the glasses. While the screen is off, the glasses' own "
                + "music controls (next, pause) don't work until you unlock the phone.",
                core.screenOffMode(), core::setScreenOffMode);
    }

    private void buildMotion() {
        motionState = switchCard("Silence ring movement", "Some ring firmware sends a key whenever the ring moves, and "
                + "that key can turn the screen off. This tells the ring not to send it.",
                core.motionOff(), core::setMotionOff);
    }

    private void buildEink() {
        switchCard("E-ink look", "White page, black lines and no motion.", core.einkLook(), on -> {
            core.setEinkLook(on);
            recreate();
        });
    }

    /** Returns a line under the text for the current state; hidden while empty. */
    private TextView switchCard(String title, String text, boolean checked, Choice c) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, dp(16), 0, dp(16));
        row.setBackgroundResource(R.drawable.row);
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.heading(this, title));
        texts.addView(Ui.text(this, text, Ui.SMALL, R.color.text_secondary), Ui.below(this, 4));
        TextView state = Ui.text(this, "", Ui.SMALL, R.color.text_primary);
        state.setVisibility(View.GONE);
        texts.addView(state, Ui.below(this, 8));
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch s = new Switch(this);
        s.setContentDescription(title);
        s.setChecked(checked);
        s.setSaveEnabled(false); // the stored setting is the only source
        if (Ui.eink) {
            int[][] states = {{android.R.attr.state_checked}, {}};
            s.setThumbTintList(new ColorStateList(states, new int[]{0xFF000000, 0xFF777777}));
            s.setTrackTintList(new ColorStateList(states, new int[]{0xFF000000, 0xFF777777}));
        }
        s.setOnCheckedChangeListener((b, on) -> c.set(on));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMarginStart(dp(16));
        row.addView(s, p);
        row.setOnClickListener(v -> s.toggle());
        card(HOME, row);
        return state;
    }

    // ------------------------------------------------------------------ setup

    private void buildSetup() {
        setup = new Fold(this, "Steps", false);
        step(0, "Bluetooth permission", reader ? "Lets the app find the ring" : "Lets the bridge reach the ring and the glasses", v -> requestBluetooth());
        step(1, "Ring", "Pair it with this " + device(), v -> togglePairing());
        buildPairing();
        step(2, "Ring service", "Turn on R08 Ring Bridge in Accessibility", v -> openAccessibility());
        if (reader) {
            setup.body.addView(Ui.text(this, "That's all: open your book and use the ring. The bridge, the battery "
                    + "setting and the glasses aren't needed here.", Ui.SMALL, R.color.text_secondary), Ui.below(this, 8));
            card(SETUP, setup);
            return;
        }
        step(3, "Bridge", "Tap to start or restart it", v -> startBridge());
        step(4, "Battery", "Set R08 Ring Bridge to Unrestricted, so it keeps working while locked",
                v -> startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        setup.body.addView(Ui.text(this, "Then connect the glasses: in MemoMind, open Memo Lab, Third-party devices, "
                + "remove the ring if it's there and pair this phone.",
                Ui.SMALL, R.color.text_secondary), Ui.below(this, 8));
        card(SETUP, setup);
    }

    private void step(int i, String title, String text, View.OnClickListener l) {
        stepTitles[i] = title;
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(dp(56));
        row.setPadding(0, dp(8), 0, dp(8));
        row.setBackgroundResource(R.drawable.row);
        stepMarks[i] = Ui.text(this, String.valueOf(i + 1), Ui.BODY, R.color.warning);
        stepMarks[i].setTypeface(Ui.MONOSPACED);
        stepMarks[i].setGravity(Gravity.CENTER);
        row.addView(stepMarks[i], new LinearLayout.LayoutParams(dp(20), ViewGroup.LayoutParams.WRAP_CONTENT));
        stepChecks[i] = Ui.icon(this, R.drawable.ic_check, R.color.text_primary);
        row.addView(stepChecks[i], new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.mono(this, title, Ui.BODY, R.color.text_primary));
        texts.addView(Ui.text(this, text, Ui.SMALL, R.color.text_secondary));
        row.addView(texts, Ui.share(this, 16));
        row.setOnClickListener(l);
        stepRows[i] = row;
        setup.body.addView(row);
    }

    // ------------------------------------------------------------------ pairing the ring

    private void buildPairing() {
        pairBox = Ui.column(this);
        pairBox.setPadding(dp(36), 0, 0, dp(12));
        pairText = Ui.text(this, "", Ui.SMALL, R.color.text_primary);
        pairText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        pairBox.addView(pairText, Ui.below(this, 4));
        pairList = Ui.column(this);
        pairBox.addView(pairList, Ui.below(this, 4));
        pairSearch = Ui.button(this, "Search", false, v -> {
            if (core.pairing.isSearching()) core.pairing.stopSearch();
            else searchRing();
        });
        pairBox.addView(Ui.button(this, "Bluetooth settings", true,
                v -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))), Ui.below(this, 8));
        pairBox.addView(pairSearch, Ui.below(this, 8));
        pairBox.setVisibility(View.GONE);
        setup.body.addView(pairBox);
    }

    private void togglePairing() {
        if (pairBox.getVisibility() == View.VISIBLE) {
            core.pairing.stopSearch();
            pairBox.setVisibility(View.GONE);
        } else {
            pairBox.setVisibility(View.VISIBLE);
        }
    }

    private void searchRing() {
        pairBox.setVisibility(View.VISIBLE);
        if (!hasBluetooth() || !core.pairing.hasPermission()) {
            requestPermissions(Device.permissions(), SEARCH_AFTER_PERMISSION);
            return;
        }
        core.pairing.search();
        refresh();
    }

    private void refreshPairing() {
        boolean searching = core.pairing.isSearching();
        setText(pairSearch, searching ? "Stop" : "Search here instead");
        List<RingPairing.Found> found = core.pairing.found();
        setText(pairText, searching ? (found.isEmpty() ? "Searching. Tap the ring to wake it" : "Pick the ring below")
                : !core.pairing.message().isEmpty() ? core.pairing.message()
                : pairedRing != null ? pairedRing + " is paired" + (ringConnected() ? " and connected" : ", not connected")
                : "Pair it in Bluetooth settings: that also connects it. The ring keeps only one pairing, so remove it "
                + "from other devices first.");
        StringBuilder key = new StringBuilder();
        for (RingPairing.Found f : found) key.append(f.device.getAddress()).append('|');
        if (key.toString().equals(pairShown)) return; // rebuild only when the list changed
        pairShown = key.toString();
        pairList.removeAllViews();
        for (RingPairing.Found f : found) {
            LinearLayout row = Ui.row(this);
            row.setMinimumHeight(dp(48));
            row.setBackgroundResource(R.drawable.row);
            TextView name = Ui.mono(this, f.name, Ui.BODY, f.ring ? R.color.text_primary : R.color.text_secondary);
            row.addView(name, Ui.share(this, 0));
            TextView pair = Ui.mono(this, "Pair", Ui.SMALL, f.ring ? R.color.signal : R.color.text_muted);
            row.addView(pair);
            row.setOnClickListener(v -> core.pairing.pair(f.device));
            pairList.addView(row);
        }
    }

    private boolean[] stepsDone() {
        if (reader) return new boolean[]{hasBluetooth(), pairedRing != null, core.accessibilityConnected};
        return new boolean[]{
                hasBluetooth(),
                pairedRing != null,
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
     * The steps are open while one is missing and fold away once all are done. Looks only at what the user
     * has to set, not at services that are still starting. Called on resume, so nothing moves while the
     * user is looking at the screen.
     */
    private void foldSetup() {
        boolean complete = hasBluetooth() && pairedRing != null && accessibilityEnabled()
                && (reader || batteryUnrestricted());
        if (setupWasComplete != null && setupWasComplete == complete) return;
        setupWasComplete = complete;
        setup.setOpen(!complete, false);
    }

    // ------------------------------------------------------------------ timing and ring name

    private void buildTiming() {
        timing = new Fold(this, "Timing", false);
        numberSetting("Tap window, ms", "Longest gap between the taps of one multi-tap", "window_ms", 350);
        numberSetting("Combo buffer, ms", "How long a tap waits for a slide, and a slide for a tap", "combo_ms", 500);
        card(GESTURES, timing);
    }

    private void buildRingName() {
        ringName = new Fold(this, "Ring name", false);
        textSetting("Name contains", "Only keys from a device with this in its name are used",
                "ring_filter", "R08");
        card(SETUP, ringName);
    }

    private void numberSetting(String label, String help, String key, int def) {
        EditText e = field(timing, label, help, InputType.TYPE_CLASS_NUMBER);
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
        EditText e = field(ringName, label, help,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setText(core.prefs.getString(key, def));
        saveOn(e, () -> {
            String old = core.prefs.getString(key, def);
            String value = e.getText().toString().trim();
            if (value.isEmpty()) value = old; // an empty name would match no ring
            if (!value.equals(old)) core.prefs.edit().putString(key, value).apply();
            setText(e, value);
        });
    }

    private EditText field(Fold fold, String label, String help, int type) {
        TextView l = Ui.text(this, label, Ui.BODY, R.color.text_primary);
        fold.body.addView(l, Ui.below(this, fold.body.getChildCount() == 0 ? 0 : 20));
        fold.body.addView(Ui.text(this, help, Ui.SMALL, R.color.text_secondary));
        EditText e = new EditText(this);
        e.setId(View.generateViewId());
        e.setSaveEnabled(false);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setTextSize(Ui.BODY);
        e.setTypeface(Ui.MONOSPACED);
        e.setTextColor(getColor(R.color.text_primary));
        e.setBackgroundResource(R.drawable.btn_secondary);
        e.setPadding(dp(12), 0, dp(12), 0);
        e.setMinHeight(dp(48));
        l.setLabelFor(e.getId());
        fold.body.addView(e, Ui.below(this, 8));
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
        timing.setSummary(core.windowMs() + " / " + core.comboMs() + " ms", R.color.text_secondary);
        ringName.setSummary(core.ringFilter(), R.color.text_secondary);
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
        box.addView(Ui.text(this, reader ? "Newest first: each ring key, the gesture it became and the page turn."
                : "Newest first. To check the locked phone: lock it, use the ring, unlock, and see "
                + "whether the keys arrived and were sent.", Ui.SMALL, R.color.text_secondary));
        eventLog = Ui.text(this, "", Ui.MONO, R.color.text_secondary);
        eventLog.setTypeface(Typeface.MONOSPACE);
        eventLog.setLineSpacing(0, 1.25f);
        eventLog.setTextIsSelectable(true);
        box.addView(eventLog, Ui.below(this, 12));
        box.setPadding(0, 0, 0, dp(16));
        card(SETUP, box);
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
        pairedRing = core.pairing.pairedRing();
        refreshHeader();
        refreshDetails();
        refreshRingMode();
        refreshSetup();
        refreshPairing();
        refreshKeys();
        setText(motionState, core.motionText());
        motionState.setVisibility(core.motionText().isEmpty() ? View.GONE : View.VISIBLE);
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
        return Device.bluetoothAllowed(this);
    }

    private void requestBluetooth() {
        requestPermissions(Device.permissions(), 1);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (hasBluetooth()) {
            core.startBridge();
            if (requestCode == SEARCH_AFTER_PERMISSION) core.pairing.search();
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

    private String device() {
        return reader ? "e-reader" : "phone";
    }

    private void openAccessibility() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void startBridge() {
        if (!hasBluetooth()) { requestBluetooth(); return; }
        core.hid.stop();
        core.startBridge();
    }

    // ------------------------------------------------------------------ layout

    private int dp(int v) {
        return Ui.dp(this, v);
    }

    /** Adds a part of a page as a card under the ones before it. */
    private void card(int page, View content) {
        FrameLayout card = new FrameLayout(this);
        card.setBackgroundResource(R.drawable.card);
        card.setPadding(dp(16), 0, dp(16), 0);
        card.addView(content);
        pages[page].addView(card, Ui.below(this, 12));
    }
}
