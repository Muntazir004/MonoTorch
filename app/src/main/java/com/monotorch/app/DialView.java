package com.monotorch.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** Rotary intensity dial with 10 positions. */
final class DialView extends View {

    interface OnLevel {
        void changed(int level);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean animate;
    private final OnLevel listener;
    private int level;
    private float shown;
    private ValueAnimator animator;

    DialView(Context c, int level, boolean animate, OnLevel listener) {
        super(c);
        this.level = level;
        this.shown = level;
        this.animate = animate;
        this.listener = listener;
        setContentDescription("Intensity dial");
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int size = Math.min(width, Ui.dp(getContext(), 260));
        setMeasuredDimension(width, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(cx, cy) * 0.78f;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 1; i <= 10; i++) {
            double a = Math.toRadians(135 + (i - 1) * 30);
            paint.setColor(i <= level ? Color.WHITE : Color.DKGRAY);
            paint.setStrokeWidth(Ui.dp(getContext(), 3 + i / 2));
            canvas.drawLine(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r,
                    cx + (float) Math.cos(a) * r * 1.2f, cy + (float) Math.sin(a) * r * 1.2f, paint);
        }

        paint.setColor(Color.WHITE);
        paint.setStrokeWidth(Ui.dp(getContext(), 2));
        canvas.drawCircle(cx, cy, r * 0.8f, paint);

        double a = Math.toRadians(135 + (shown - 1) * 30);
        paint.setStrokeWidth(Ui.dp(getContext(), 6));
        canvas.drawLine(cx + (float) Math.cos(a) * r * 0.52f, cy + (float) Math.sin(a) * r * 0.52f,
                cx + (float) Math.cos(a) * r * 0.74f, cy + (float) Math.sin(a) * r * 0.74f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(r * 0.42f);
        canvas.drawText(String.valueOf(level), cx, cy + r * 0.14f, paint);
        paint.setTextSize(r * 0.11f);
        paint.setColor(Color.LTGRAY);
        canvas.drawText("INTENSITY", cx, cy + r * 0.34f, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getAction();
        if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_MOVE) return true;
        // Stop the page from scrolling while the dial is being turned.
        getParent().requestDisallowInterceptTouchEvent(true);
        double angle = Math.toDegrees(Math.atan2(event.getY() - getHeight() / 2f,
                event.getX() - getWidth() / 2f));
        double turn = (angle - 135 + 720) % 360;
        if (turn > 270) turn = turn > 315 ? 0 : 270;
        set(1 + (int) Math.round(turn / 30));
        return true;
    }

    private void set(int value) {
        if (value == level) return;
        level = value;
        if (animator != null) animator.cancel();
        if (animate) {
            animator = ValueAnimator.ofFloat(shown, value);
            animator.setDuration(140);
            animator.addUpdateListener(a -> {
                shown = (Float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            shown = value;
        }
        invalidate();
        listener.changed(value);
    }
}
