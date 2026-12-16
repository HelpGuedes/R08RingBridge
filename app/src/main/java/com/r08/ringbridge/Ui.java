package com.r08.ringbridge;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small builders shared by the screen: one spacing grid (4dp), one type scale, colours from resources. */
final class Ui {
    static final int TITLE = 22;
    static final int SECTION = 15;
    static final int BODY = 14;
    static final int SMALL = 13;
    static final int MONO = 12;

    /** Names, values and buttons are monospaced like a display; explanations stay in the normal typeface. */
    static final Typeface MONOSPACED = Typeface.MONOSPACE;

    /** E-ink look: white page, black lines, no motion. Set when the screen is created. */
    static boolean eink;

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(c.getColor(color));
        t.setLineSpacing(0, 1.1f);
        return t;
    }

    /** A name or a value. */
    static TextView mono(Context c, String s, int sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(MONOSPACED);
        return t;
    }

    static TextView heading(Context c, String s) {
        TextView t = text(c, s, SECTION, R.color.text_primary);
        t.setTypeface(MONOSPACED);
        t.setAccessibilityHeading(true);
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static ImageView icon(Context c, int drawable, int tint) {
        ImageView i = new ImageView(c);
        i.setImageResource(drawable);
        i.setColorFilter(c.getColor(tint));
        i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return i;
    }

    static Button button(Context c, String s, boolean primary, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setLetterSpacing(0);
        b.setTypeface(MONOSPACED);
        b.setTextColor(c.getColor(primary ? R.color.on_primary : R.color.text_primary));
        b.setBackgroundResource(primary ? R.drawable.btn_primary : R.drawable.btn_secondary);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 48));
        b.setMinimumHeight(dp(c, 48));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        b.setOnClickListener(l);
        return b;
    }

    /** Full width, natural height, with a gap above. */
    static LinearLayout.LayoutParams below(Context c, int gapDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, gapDp);
        return p;
    }

    /** A share of a horizontal row, with a gap before it. */
    static LinearLayout.LayoutParams share(Context c, int gapDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setMarginStart(dp(c, gapDp));
        return p;
    }
}
