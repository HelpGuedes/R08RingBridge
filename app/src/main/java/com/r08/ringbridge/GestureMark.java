package com.r08.ringbridge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Draws a gesture the way it is made: a dot for each tap, an arrow for each slide, left to right. */
final class GestureMark extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String steps; // '.' tap, '^' slide up, 'v' slide down

    GestureMark(Context c, String gesture) {
        super(c);
        steps = steps(gesture);
        int color = c.getColor(R.color.live);
        fill.setColor(color);
        line.setColor(color);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Ui.dp(c, 2));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    static String steps(String gesture) {
        switch (gesture) {
            case "slide_up": return "^";
            case "slide_down": return "v";
            case "tap1": return ".";
            case "tap2": return "..";
            case "tap3": return "...";
            case "tap4": return "....";
            case "tap_slide_up": return ".^";
            case "tap_slide_down": return ".v";
            case "slide_up_tap": return "^.";
            case "slide_down_tap": return "v.";
            default: return "";
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Ui.dp(getContext(), 60), Ui.dp(getContext(), 20));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float u = getResources().getDisplayMetrics().density;
        float cy = getHeight() / 2f;
        float x = u;
        for (int i = 0; i < steps.length(); i++) {
            char s = steps.charAt(i);
            if (s == '.') {
                canvas.drawCircle(x + 3.5f * u, cy, 3.5f * u, fill);
                x += 11 * u;
            } else {
                float d = s == '^' ? -1 : 1;
                float cx = x + 5 * u;
                float tip = cy + d * 7 * u;
                canvas.drawLine(cx, cy - d * 7 * u, cx, tip, line);
                canvas.drawLine(cx, tip, cx - 4.5f * u, tip - d * 4.5f * u, line);
                canvas.drawLine(cx, tip, cx + 4.5f * u, tip - d * 4.5f * u, line);
                x += 15 * u;
            }
        }
    }
}
