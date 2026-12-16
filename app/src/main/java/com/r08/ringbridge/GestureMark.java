package com.r08.ringbridge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Draws a gesture the way it is made: a dot for each tap, a dotted arrow for each slide, left to right. */
final class GestureMark extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String steps; // '.' tap, '^' slide up, 'v' slide down

    GestureMark(Context c, String gesture) {
        super(c);
        steps = steps(gesture);
        paint.setColor(c.getColor(R.color.text_primary));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Red marks the gesture made last. */
    void setLast(boolean last) {
        int color = getContext().getColor(last ? R.color.signal : R.color.text_primary);
        Paint.Style style = last && Ui.eink ? Paint.Style.STROKE : Paint.Style.FILL; // e-ink: open dots
        if (color == paint.getColor() && style == paint.getStyle()) return;
        paint.setColor(color);
        paint.setStyle(style);
        paint.setStrokeWidth(getResources().getDisplayMetrics().density);
        invalidate();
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
        setMeasuredDimension(Ui.dp(getContext(), 60), Ui.dp(getContext(), 24));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float u = getResources().getDisplayMetrics().density;
        float cy = getHeight() / 2f;
        float pitch = 3 * u;
        float x = 0;
        for (int i = 0; i < steps.length(); i++) {
            char s = steps.charAt(i);
            if (s == '.') {
                canvas.drawCircle(x + 4 * u, cy, 4 * u, paint);
                x += 12 * u;
            } else {
                String[] arrow = s == '^' ? Dots.UP : Dots.DOWN;
                DotIcon.draw(canvas, arrow, x, cy - arrow.length * pitch / 2, pitch, paint);
                x += 5 * pitch + 4 * u;
            }
        }
    }
}
