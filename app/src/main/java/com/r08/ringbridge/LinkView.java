package com.r08.ringbridge;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.PathInterpolator;

/** The chain at a glance: ring, phone, glasses, and whether each link between them carries anything. */
final class LinkView extends View {
    static final int UNKNOWN = 0;
    static final int LIVE = 1;
    static final int BROKEN = 2;

    private final Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint link = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DashPathEffect dash;
    private final float u;
    private final float textSize;

    private int ringLink = UNKNOWN;
    private int glassesLink = UNKNOWN;
    private String ringText = "";
    private String phoneText = "";
    private String glassesText = "";
    private ValueAnimator pulse;
    private float pulseAt = -1; // 0-1 ring to phone, 1-2 phone to glasses

    LinkView(Context c) {
        super(c);
        u = getResources().getDisplayMetrics().density;
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Ui.SMALL, getResources().getDisplayMetrics());
        shape.setStyle(Paint.Style.STROKE);
        shape.setStrokeWidth(1.5f * u);
        shape.setStrokeCap(Paint.Cap.ROUND);
        shape.setColor(c.getColor(R.color.text_primary));
        link.setStyle(Paint.Style.STROKE);
        link.setStrokeWidth(2 * u);
        link.setStrokeCap(Paint.Cap.ROUND);
        dot.setColor(c.getColor(R.color.live));
        label.setTextSize(textSize);
        label.setTextAlign(Paint.Align.CENTER);
        label.setColor(c.getColor(R.color.text_secondary));
        dash = new DashPathEffect(new float[]{4 * u, 6 * u}, 0);
    }

    void set(int ringLink, String ringText, String phoneText, int glassesLink, String glassesText) {
        this.ringLink = ringLink;
        this.ringText = ringText;
        this.phoneText = phoneText;
        this.glassesLink = glassesLink;
        this.glassesText = glassesText;
        String d = "Ring: " + ringText + ". Phone: " + phoneText + ". Glasses: " + glassesText;
        if (!d.contentEquals(getContentDescription() == null ? "" : getContentDescription())) setContentDescription(d);
        invalidate();
    }

    /** A dot runs from the ring to the glasses: a gesture just went through. */
    void pulse() {
        if (pulse != null) pulse.cancel();
        pulse = ValueAnimator.ofFloat(0f, 2f);
        pulse.setDuration(500);
        pulse.setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f));
        pulse.addUpdateListener(a -> {
            float v = (float) a.getAnimatedValue();
            pulseAt = v >= 2f ? -1 : v;
            invalidate();
        });
        pulse.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (pulse != null) pulse.cancel();
        pulseAt = -1;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(60 * u + textSize * 1.5f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float cy = 26 * u;
        float ring = w / 6;
        float phone = w / 2;
        float glasses = w * 5 / 6;

        canvas.drawCircle(ring, cy, 17 * u, shape);
        canvas.drawCircle(ring, cy, 11 * u, shape);

        canvas.drawRoundRect(phone - 13 * u, cy - 21 * u, phone + 13 * u, cy + 21 * u, 5 * u, 5 * u, shape);
        canvas.drawLine(phone - 4 * u, cy + 15 * u, phone + 4 * u, cy + 15 * u, shape);

        canvas.drawRoundRect(glasses - 26 * u, cy - 8 * u, glasses - 4 * u, cy + 9 * u, 6 * u, 6 * u, shape);
        canvas.drawRoundRect(glasses + 4 * u, cy - 8 * u, glasses + 26 * u, cy + 9 * u, 6 * u, 6 * u, shape);
        canvas.drawArc(glasses - 4 * u, cy - 5 * u, glasses + 4 * u, cy + 3 * u, 180, 180, false, shape);

        float a0 = ring + 26 * u;
        float a1 = phone - 22 * u;
        float b0 = phone + 22 * u;
        float b1 = glasses - 35 * u;
        drawLink(canvas, a0, a1, cy, ringLink);
        drawLink(canvas, b0, b1, cy, glassesLink);
        if (pulseAt >= 0) {
            float x = pulseAt < 1 ? a0 + (a1 - a0) * pulseAt : b0 + (b1 - b0) * (pulseAt - 1);
            canvas.drawCircle(x, cy, 5 * u, dot);
        }

        float base = 56 * u + textSize;
        canvas.drawText(ringText, ring, base, label);
        canvas.drawText(phoneText, phone, base, label);
        canvas.drawText(glassesText, glasses, base, label);
    }

    private void drawLink(Canvas canvas, float x0, float x1, float y, int state) {
        link.setColor(getContext().getColor(state == LIVE ? R.color.live
                : state == BROKEN ? R.color.warning : R.color.text_muted));
        link.setPathEffect(state == LIVE ? null : dash);
        canvas.drawLine(x0, y, x1, y, link);
    }
}
