package com.monotorch.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.Consumer;

/** Small helpers for the black and white look. */
final class Ui {

    static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static LinearLayout.LayoutParams full(Context c, int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, topMargin);
        return p;
    }

    static TextView text(LinearLayout parent, String value, int size, int color) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        parent.addView(t, full(c, 6));
        return t;
    }

    static TextView heading(LinearLayout parent, String value) {
        TextView t = text(parent, value, 13, Color.LTGRAY);
        t.setLetterSpacing(0.2f);
        t.setPadding(0, dp(parent.getContext(), 18), 0, 0);
        return t;
    }

    static TextView button(Context c, String label, boolean selected, Runnable action) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextSize(14);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(selected ? Color.BLACK : Color.WHITE);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(selected ? Color.WHITE : Color.BLACK);
        shape.setStroke(dp(c, 1), Color.WHITE);
        shape.setCornerRadius(dp(c, 10));
        b.setBackground(shape);
        b.setPadding(dp(c, 6), dp(c, 13), dp(c, 6), dp(c, 13));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    static void wideButton(LinearLayout parent, String label, Runnable action) {
        Context c = parent.getContext();
        parent.addView(button(c, label, false, action), full(c, 10));
    }

    /** Equal width views side by side. */
    static LinearLayout row(LinearLayout parent, View... views) {
        Context c = parent.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (View v : views) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            p.setMargins(dp(c, 3), 0, dp(c, 3), 0);
            row.addView(v, p);
        }
        parent.addView(row, full(c, 8));
        return row;
    }

    static void check(LinearLayout parent, String label, boolean checked, Consumer<Boolean> change) {
        Context c = parent.getContext();
        CheckBox box = new CheckBox(c);
        box.setText(label);
        box.setTextColor(Color.WHITE);
        box.setTextSize(15);
        box.setButtonTintList(ColorStateList.valueOf(Color.WHITE));
        box.setChecked(checked);
        box.setPadding(dp(c, 8), dp(c, 8), 0, dp(c, 8));
        box.setOnCheckedChangeListener((v, value) -> change.accept(value));
        parent.addView(box, full(c, 2));
    }

    static SeekBar slider(Context c, int max, int progress, Consumer<Integer> change) {
        SeekBar s = new SeekBar(c);
        s.setMax(max);
        s.setProgress(progress);
        s.setProgressTintList(ColorStateList.valueOf(Color.WHITE));
        s.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        s.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) change.accept(value);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        return s;
    }
}
