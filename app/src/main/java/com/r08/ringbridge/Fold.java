package com.r08.ringbridge;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A fold-out panel: a title row with a short summary, and a body that opens below it. */
final class Fold extends LinearLayout {
    final LinearLayout body;
    private final TextView summary;
    private final ImageView chevron;
    private final LinearLayout header;
    private boolean open;

    Fold(Context c, String title, boolean nested) {
        super(c);
        setOrientation(VERTICAL);
        header = Ui.row(c);
        header.setMinimumHeight(Ui.dp(c, nested ? 48 : 56));
        header.setBackgroundResource(R.drawable.row);
        TextView t = nested ? Ui.mono(c, title, Ui.BODY, R.color.text_primary) : Ui.heading(c, title);
        header.addView(t);
        summary = Ui.mono(c, "", Ui.SMALL, R.color.text_secondary);
        summary.setGravity(Gravity.END);
        header.addView(summary, Ui.share(c, 16));
        chevron = Ui.icon(c, R.drawable.ic_chevron_down, R.color.text_muted);
        LayoutParams cp = new LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20));
        cp.setMarginStart(Ui.dp(c, 8));
        header.addView(chevron, cp);
        header.setOnClickListener(v -> setOpen(!open, true));
        header.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.addAction(open ? AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE
                        : AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND);
            }

            @Override
            public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (action == AccessibilityNodeInfo.ACTION_EXPAND || action == AccessibilityNodeInfo.ACTION_COLLAPSE) {
                    setOpen(action == AccessibilityNodeInfo.ACTION_EXPAND, true);
                    return true;
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
        addView(header, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body = Ui.column(c);
        body.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, nested ? 0 : 16));
        body.setVisibility(GONE);
        addView(body, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    boolean isOpen() {
        return open;
    }

    void setSummary(String s, int color) {
        if (!s.contentEquals(summary.getText())) summary.setText(s);
        summary.setTextColor(getContext().getColor(color));
    }

    void setOpen(boolean on, boolean animate) {
        if (on == open) return;
        open = on;
        chevron.animate().cancel();
        body.animate().cancel();
        body.setVisibility(on ? VISIBLE : GONE);
        body.setAlpha(1f);
        if (!animate || Ui.eink) {
            chevron.setRotation(on ? 180 : 0);
            return;
        }
        PathInterpolator ease = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        chevron.animate().rotation(on ? 180 : 0).setDuration(200).setInterpolator(ease);
        if (on) {
            body.setAlpha(0f);
            body.animate().alpha(1f).setDuration(200).setInterpolator(ease);
        }
    }
}
