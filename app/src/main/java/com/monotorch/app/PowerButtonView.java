package com.monotorch.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** The big round on/off button. */
final class PowerButtonView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private final boolean animate;
    private ValueAnimator pulse;
    private float phase;
    private boolean on;

    PowerButtonView(Context c, boolean animate) {
        super(c);
        this.animate = animate;
        setClickable(true);
        setContentDescription("Torch on or off");
    }

    void setOn(boolean value) {
        on = value;
        if (on && animate && pulse == null) {
            pulse = ValueAnimator.ofFloat(0f, 1f);
            pulse.setDuration(1400);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.addUpdateListener(a -> {
                phase = (Float) a.getAnimatedValue();
                invalidate();
            });
            pulse.start();
        } else if (!on) {
            stopPulse();
        }
        invalidate();
    }

    private void stopPulse() {
        if (pulse != null) pulse.cancel();
        pulse = null;
        phase = 0;
    }

    @Override
    protected void onDetachedFromWindow() {
        stopPulse();
        super.onDetachedFromWindow();
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (animate) {
            float scale = pressed ? 0.93f : 1f;
            animate().scaleX(scale).scaleY(scale).setDuration(90).start();
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), Ui.dp(getContext(), 210));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Ui.dp(getContext(), 78);

        if (on && pulse != null) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 2));
            paint.setColor(Color.argb((int) (200 * (1 - phase)), 255, 255, 255));
            canvas.drawCircle(cx, cy, r + phase * Ui.dp(getContext(), 24), paint);
        }

        paint.setStyle(on ? Paint.Style.FILL : Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 3));
        paint.setColor(Color.WHITE);
        canvas.drawCircle(cx, cy, r, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Ui.dp(getContext(), 8));
        paint.setColor(on ? Color.BLACK : Color.WHITE);
        float s = r * 0.4f;
        arc.set(cx - s, cy - s, cx + s, cy + s);
        canvas.drawArc(arc, -55, 290, false, paint);
        canvas.drawLine(cx, cy - s * 1.25f, cx, cy - s * 0.2f, paint);
    }
}
