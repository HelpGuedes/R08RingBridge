package com.r08.ringbridge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A small pattern from Dots, drawn as dots. */
final class DotIcon extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String[] pattern;
    private final float pitch;

    DotIcon(Context c, String[] pattern, float pitchDp, int color) {
        super(c);
        this.pattern = pattern;
        pitch = pitchDp * getResources().getDisplayMetrics().density;
        paint.setColor(c.getColor(color));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setColor(int color) {
        paint.setColor(getContext().getColor(color));
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension((int) Math.ceil(pattern[0].length() * pitch), (int) Math.ceil(pattern.length * pitch));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        draw(canvas, pattern, 0, 0, pitch, paint);
    }

    static void draw(Canvas canvas, String[] pattern, float x, float y, float pitch, Paint paint) {
        for (int r = 0; r < pattern.length; r++) {
            for (int c = 0; c < pattern[r].length(); c++) {
                if (pattern[r].charAt(c) == '#') {
                    canvas.drawCircle(x + (c + 0.5f) * pitch, y + (r + 0.5f) * pitch, pitch * 0.4f, paint);
                }
            }
        }
    }
}
