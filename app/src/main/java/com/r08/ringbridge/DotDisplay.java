package com.r08.ringbridge;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.Arrays;

/**
 * The dot display on the Home tab. Top: ring, phone and glasses with the links between them. Bottom: one
 * word for the state, replaced for two seconds by the gesture just made. The red dot is the signal: it
 * runs from the ring to the glasses with each gesture and rests there while everything is connected.
 */
final class DotDisplay extends View {
    static final int UNKNOWN = 0;
    static final int LIVE = 1;
    static final int BROKEN = 2;

    private static final int COLS = 55;
    private static final int ROWS = 27;
    private static final int TOP = 3;      // first row of the ring and phone
    private static final int MIDDLE = 8;   // row of the links
    private static final int WORD = 17;    // first row of the word
    private static final int[] LINK_A = {16, 18, 20};
    private static final int[] LINK_B = {33, 35, 37};

    private static final byte OFF = 0;
    private static final byte ON = 1;
    private static final byte SIGNAL = 2;
    private static final byte WARN = 3;

    private final byte[][] grid = new byte[ROWS][COLS];
    private final Paint[] paints = new Paint[4];
    private final Runnable endGesture = () -> {
        gesture = "";
        invalidate();
    };

    private int ringLink = UNKNOWN;
    private int glassesLink = UNKNOWN;
    private String word = "";
    private String gesture = "";
    private ValueAnimator run;
    private int runAt = -1; // 0-5: which link dot the signal is on

    DotDisplay(Context c) {
        super(c);
        int[] colors = {R.color.dot_off, R.color.text_primary, R.color.signal, R.color.warning};
        for (int i = 0; i < colors.length; i++) {
            paints[i] = new Paint(Paint.ANTI_ALIAS_FLAG);
            paints[i].setColor(c.getColor(colors[i]));
        }
        setBackgroundResource(R.drawable.card);
    }

    /** word: up to 9 capital letters. The texts are for screen readers. */
    void set(int ringLink, String ringText, String phoneText, int glassesLink, String glassesText, String word) {
        this.ringLink = ringLink;
        this.glassesLink = glassesLink;
        this.word = word;
        String d = "Ring: " + ringText + ". Phone: " + phoneText + ". Glasses: " + glassesText;
        CharSequence old = getContentDescription();
        if (old == null || !d.contentEquals(old)) setContentDescription(d);
        invalidate();
    }

    /** Shows a gesture; sent = it also went to the glasses, so the signal runs along the links. */
    void play(String gestureId, boolean sent) {
        gesture = GestureMark.steps(gestureId);
        removeCallbacks(endGesture);
        postDelayed(endGesture, 2000);
        if (run != null) run.cancel();
        runAt = -1;
        if (sent) {
            run = ValueAnimator.ofInt(0, LINK_A.length + LINK_B.length - 1);
            run.setDuration(480);
            run.setInterpolator(new LinearInterpolator());
            run.addUpdateListener(a -> {
                runAt = (int) a.getAnimatedValue();
                invalidate();
            });
            run.start();
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (run != null) run.cancel();
        removeCallbacks(endGesture);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, Math.round((float) width * ROWS / COLS));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        for (byte[] row : grid) Arrays.fill(row, OFF);
        ring(7, MIDDLE, 5.1f);
        stamp(Dots.PHONE, 24, TOP, ON);
        stamp(Dots.GLASSES, 40, MIDDLE - 2, ON);
        link(LINK_A, ringLink);
        link(LINK_B, glassesLink);
        if (ringLink == LIVE && glassesLink == LIVE) {
            int at = runAt < 0 ? LINK_A.length + LINK_B.length - 1 : runAt;
            grid[MIDDLE][at < LINK_A.length ? LINK_A[at] : LINK_B[at - LINK_A.length]] = SIGNAL;
        }
        if (gesture.isEmpty()) {
            word();
        } else {
            gesture();
        }

        float pitch = (float) getWidth() / COLS;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                // leave the outermost dots out so the display keeps a margin inside its rounded corners
                if (r == 0 || c == 0 || r == ROWS - 1 || c == COLS - 1) continue;
                canvas.drawCircle((c + 0.5f) * pitch, (r + 0.5f) * pitch, pitch * 0.36f, paints[grid[r][c]]);
            }
        }
    }

    private void ring(int cx, int cy, float radius) {
        for (int r = cy - 6; r <= cy + 6; r++) {
            for (int c = cx - 6; c <= cx + 6; c++) {
                if (Math.abs(Math.hypot(c - cx, r - cy) - radius) < 0.55) grid[r][c] = ON;
            }
        }
    }

    private void link(int[] cols, int state) {
        if (state == UNKNOWN) return; // unlit
        if (state == LIVE) {
            for (int c : cols) grid[MIDDLE][c] = ON;
            return;
        }
        int c = cols[1]; // broken: an amber cross where the link should be
        grid[MIDDLE][c] = WARN;
        grid[MIDDLE - 1][c - 1] = WARN;
        grid[MIDDLE - 1][c + 1] = WARN;
        grid[MIDDLE + 1][c - 1] = WARN;
        grid[MIDDLE + 1][c + 1] = WARN;
    }

    private void word() {
        int c = (COLS - (word.length() * 6 - 1)) / 2;
        for (int i = 0; i < word.length(); i++, c += 6) {
            int[] bits = Dots.letter(word.charAt(i));
            for (int x = 0; x < 5; x++) {
                for (int y = 0; y < 7; y++) {
                    if ((bits[x] >> y & 1) != 0 && c + x > 0 && c + x < COLS) grid[WORD + y][c + x] = ON;
                }
            }
        }
    }

    private void gesture() {
        int width = -3;
        for (char s : gesture.toCharArray()) width += (s == '.' ? 4 : 5) + 3;
        int c = (COLS - width) / 2;
        for (char s : gesture.toCharArray()) {
            if (s == '.') stamp(Dots.TAP, c, WORD + 1, SIGNAL);
            else stamp(s == '^' ? Dots.UP : Dots.DOWN, c, WORD, SIGNAL);
            c += (s == '.' ? 4 : 5) + 3;
        }
    }

    private void stamp(String[] pattern, int col, int row, byte color) {
        for (int r = 0; r < pattern.length; r++) {
            for (int c = 0; c < pattern[r].length(); c++) {
                if (pattern[r].charAt(c) == '#') grid[row + r][col + c] = color;
            }
        }
    }
}
