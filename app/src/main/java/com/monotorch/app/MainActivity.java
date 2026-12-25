package com.monotorch.app;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final String[] TABS = {"TORCH", "WIDGET", "SHORTCUT", "SETTINGS"};
    private static final String[][] PRESETS = {
            {"B", "Vol+ and Vol− together"},
            {"UU", "Vol+ twice"},
            {"DD", "Vol− twice"},
            {"UUU", "Vol+ three times"},
            {"DDD", "Vol− three times"},
            {"u", "Hold Vol+"},
            {"d", "Hold Vol−"},
            {"UD", "Vol+ then Vol−"},
            {"DU", "Vol− then Vol+"},
            {"U", "Vol+ once"},
            {"D", "Vol− once"},
            {"PPP", "Power three times"},
            {"PPPP", "Power four times"},
            {"PP", "Power twice"},
            {"UP", "Vol+ then Power"},
            {"DP", "Vol− then Power"},
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private TorchEngine torch;
    private LinearLayout tabs;
    private LinearLayout content;
    private ScrollView scroll;
    private int tab;
    private PowerButtonView powerButton;
    private TextView status;

    private final Runnable torchChanged = this::updateStatus;
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = new Prefs(this);
        torch = TorchEngine.get(this);
        tab = saved != null ? saved.getInt("tab") : getIntent().getIntExtra("tab", 0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        TextView title = Ui.text(root, "MONO TORCH", 20, Color.WHITE);
        title.setLetterSpacing(0.35f);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));

        tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.VERTICAL);
        tabs.setPadding(Ui.dp(this, 9), 0, Ui.dp(this, 9), 0);
        root.addView(tabs, Ui.full(this, 0));

        scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), Ui.dp(this, 40));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        tab = intent.getIntExtra("tab", tab);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        torch.addListener(torchChanged);
        render(false);
        TorchService.sync(this);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        torch.removeListener(torchChanged);
        handler.removeCallbacks(ticker);
        ShortcutService.testing = false;
        ShortcutService.logListener = null;
        super.onPause();
    }

    private void render(boolean moved) {
        int y = scroll.getScrollY();
        tabs.removeAllViews();
        TextView[] buttons = new TextView[TABS.length];
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            buttons[i] = Ui.button(this, TABS[i], tab == i, () -> {
                tab = index;
                ShortcutService.testing = false;
                ShortcutService.logListener = null;
                render(true);
            });
            buttons[i].setTextSize(11);
        }
        Ui.row(tabs, buttons);

        content.removeAllViews();
        powerButton = null;
        status = null;
        if (tab == 0) torchTab();
        else if (tab == 1) widgetTab();
        else if (tab == 2) shortcutTab();
        else settingsTab();
        updateStatus();

        if (moved) {
            scroll.scrollTo(0, 0);
            if (prefs.get("anim", true)) {
                content.setAlpha(0f);
                content.setTranslationY(Ui.dp(this, 20));
                content.animate().alpha(1f).translationY(0f).setDuration(220).start();
            }
        } else {
            scroll.post(() -> scroll.scrollTo(0, y));
        }
    }

    private void updateStatus() {
        if (powerButton != null) powerButton.setOn(torch.isOn());
        if (status == null) return;
        String s = torch.isOn() ? "ON · " + torch.live().summary() : "OFF";
        if (torch.isOn() && torch.live().mode == Profile.BLINK && torch.measuredRate() > 0) {
            s += String.format(Locale.US, "\nActual speed: %.1f blinks/s", torch.measuredRate());
        }
        if (torch.error() != null) s += "\n" + torch.error();
        status.setText(s);
    }

    private void torchTab() {
        status = Ui.text(content, "", 15, Color.WHITE);
        status.setGravity(Gravity.CENTER);
        powerButton = new PowerButtonView(this, prefs.get("anim", true));
        powerButton.setOnClickListener(v -> torch.toggle(Prefs.APP));
        content.addView(powerButton, Ui.full(this, 4));
        lightEditor(Prefs.APP);
    }

    private void widgetTab() {
        Ui.text(content, "These settings are used only by the home screen widget.", 14, Color.LTGRAY);
        Ui.wideButton(content, "ADD WIDGET TO HOME SCREEN", () -> {
            AppWidgetManager manager = AppWidgetManager.getInstance(this);
            if (manager.isRequestPinAppWidgetSupported()) {
                manager.requestPinAppWidget(new ComponentName(this, TorchWidget.class), null, null);
            } else {
                Ui.text(content, "Long press your home screen → Widgets → Mono Torch.", 14, Color.WHITE);
            }
        });
        lightEditor(Prefs.WIDGET);
    }

    private void save(String name, Profile p) {
        prefs.save(name, p);
        torch.apply(name);
        TorchWidget.refresh(this);
    }

    private void lightEditor(String name) {
        Profile p = prefs.profile(name);

        Ui.heading(content, "MODE");
        TextView[] modes = new TextView[Profile.MODES.length];
        for (int i = 0; i < modes.length; i++) {
            final int mode = i;
            modes[i] = Ui.button(this, Profile.MODES[i], p.mode == i, () -> {
                Profile now = prefs.profile(name);
                now.mode = mode;
                save(name, now);
                render(false);
            });
        }
        Ui.row(content, modes);

        Ui.heading(content, "BLINK SPEED (used in Blink mode)");
        TextView value = Ui.text(content, p.speed + " blinks per second", 18, Color.WHITE);
        SeekBar speed = Ui.slider(this, 99, p.speed - 1, progress -> {
            Profile now = prefs.profile(name);
            now.speed = progress + 1;
            value.setText(now.speed + " blinks per second");
            save(name, now);
        });
        content.addView(speed, Ui.full(this, 0));
        TextView minus = Ui.button(this, "− 1", false, () -> nudgeSpeed(name, -1));
        TextView plus = Ui.button(this, "+ 1", false, () -> nudgeSpeed(name, 1));
        Ui.row(content, minus, plus);
        Ui.text(content, "The LED has a top speed set by the phone. The Torch tab shows the real speed.",
                12, Color.GRAY);

        Ui.heading(content, "INTENSITY (1 = lowest, 10 = strongest)");
        content.addView(new DialView(this, p.level, prefs.get("anim", true), level -> {
            Profile now = prefs.profile(name);
            now.level = level;
            save(name, now);
        }), Ui.full(this, 0));
        int max = torch.maxStrength();
        Ui.text(content, max > 1
                        ? "Your phone's flash has " + max + " hardware brightness steps."
                        : "Your phone reports no flash brightness control to apps, so every level looks the same.",
                12, Color.GRAY);
    }

    private void nudgeSpeed(String name, int step) {
        Profile p = prefs.profile(name);
        p.speed = Math.max(1, Math.min(100, p.speed + step));
        save(name, p);
        render(false);
    }

    private void shortcutTab() {
        Ui.heading(content, "SETUP (do all of these once)");
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        boolean allowed = enabled != null && enabled.contains(getPackageName() + "/");
        String state = ShortcutService.instance != null ? "✔ Running"
                : allowed ? "✖ Enabled but stopped by the phone: turn it off and on again"
                : "✖ Not enabled";
        Ui.text(content, "1. Accessibility service: " + state, 15, Color.WHITE);
        Ui.text(content, "If Android says \"restricted setting\", open App info, tap ⋮, "
                + "Allow restricted settings, then try again.", 12, Color.GRAY);
        Ui.wideButton(content, "OPEN ACCESSIBILITY SETTINGS",
                () -> open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        Ui.wideButton(content, "OPEN APP INFO", () -> open(appIntent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)));

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        boolean unrestricted = pm.isIgnoringBatteryOptimizations(getPackageName());
        Ui.text(content, "2. Battery: " + (unrestricted ? "✔ Unrestricted" : "✖ Restricted"), 15, Color.WHITE);
        if (!unrestricted) {
            Ui.wideButton(content, "ALLOW BACKGROUND USE",
                    () -> open(appIntent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)));
        }
        Ui.text(content, "3. In XOS settings, turn ON Auto-start for Mono Torch and lock it in recent apps.",
                15, Color.WHITE);

        Ui.heading(content, "SHORTCUT");
        Ui.check(content, "Enable button shortcut", prefs.get("shortcutOn", true),
                v -> prefs.put("shortcutOn", v));

        Ui.heading(content, "BUTTON COMBINATIONS (tick any)");
        for (String[] preset : PRESETS) {
            Ui.check(content, preset[1], prefs.triggers().contains(preset[0]),
                    v -> prefs.setTrigger(preset[0], v));
        }
        Ui.text(content, "\"Once\" options stop the volume buttons from changing volume on the lock screen. "
                + "For Power options, turn off the phone's \"press power twice for camera\" gesture.",
                12, Color.GRAY);

        Ui.heading(content, "MY OWN COMBINATION");
        String custom = prefs.custom();
        Ui.text(content, custom.isEmpty() ? "None" : PatternEngine.describe(custom), 17, Color.WHITE);
        Ui.row(content, add("+ Vol+", 'U'), add("+ Vol−", 'D'), add("+ Both", 'B'));
        Ui.row(content, add("+ Hold+", 'u'), add("+ Hold−", 'd'), add("+ Power", 'P'));
        Ui.wideButton(content, "CLEAR", () -> {
            prefs.setCustom("");
            render(false);
        });

        Ui.heading(content, "OPTIONS");
        Ui.check(content, "Also work when the phone is unlocked", prefs.get("unlocked", false),
                v -> prefs.put("unlocked", v));
        Ui.check(content, "Screen-off boost (more reliable, uses more battery)", prefs.get("boost", true),
                v -> prefs.put("boost", v));
        Ui.check(content, "Vibrate when the shortcut works", prefs.get("vibrate", true),
                v -> prefs.put("vibrate", v));
        int gap = prefs.get("gap", 600);
        TextView gapText = Ui.text(content, "Time allowed between presses: " + gap + " ms", 14, Color.WHITE);
        content.addView(Ui.slider(this, 9, (gap - 300) / 100, progress -> {
            int ms = 300 + progress * 100;
            prefs.put("gap", ms);
            gapText.setText("Time allowed between presses: " + ms + " ms");
        }), Ui.full(this, 0));

        Ui.heading(content, "TEST");
        Ui.wideButton(content, ShortcutService.testing ? "STOP TEST" : "START TEST", () -> {
            ShortcutService.testing = !ShortcutService.testing;
            render(false);
        });
        Ui.text(content, "Start the test and press your combination. To test the lock screen or screen off, "
                + "lock the phone, try it, then come back and read the log.", 12, Color.GRAY);
        TextView log = Ui.text(content, ShortcutService.LOG.toString(), 13, Color.LTGRAY);
        ShortcutService.logListener = () -> log.setText(ShortcutService.LOG.toString());

        Ui.heading(content, "LIGHT USED BY THE SHORTCUT");
        lightEditor(Prefs.SHORTCUT);
    }

    private TextView add(String label, char token) {
        return Ui.button(this, label, false, () -> {
            String c = prefs.custom();
            if (c.length() < 6) prefs.setCustom(c + token);
            render(false);
        });
    }

    private void settingsTab() {
        Ui.heading(content, "APPEARANCE");
        Ui.check(content, "Animations", prefs.get("anim", true), v -> prefs.put("anim", v));

        Ui.heading(content, "NOTIFICATION BANNER");
        Ui.check(content, "Keep the banner even when the torch is off", prefs.get("banner", false), v -> {
            prefs.put("banner", v);
            TorchService.sync(this);
        });
        Ui.wideButton(content, "NOTIFICATION SETTINGS", () -> open(
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));

        Ui.heading(content, "AUTO OFF");
        int[] minutes = {0, 5, 15, 30, 60};
        TextView[] choices = new TextView[minutes.length];
        for (int i = 0; i < minutes.length; i++) {
            final int m = minutes[i];
            choices[i] = Ui.button(this, m == 0 ? "Never" : m + "m", prefs.get("autoOff", 0) == m, () -> {
                prefs.put("autoOff", m);
                render(false);
            });
        }
        Ui.row(content, choices);

        Ui.heading(content, "SAFETY");
        Ui.text(content, "Flashing light can trigger seizures in people with photosensitive epilepsy. "
                + "A phone LED left on strong for long also gets hot.", 13, Color.LTGRAY);

        Ui.heading(content, "ABOUT");
        Ui.text(content, "Mono Torch 1.0 · open source (MIT). No internet permission, no ads.", 13, Color.LTGRAY);
    }

    private Intent appIntent(String action) {
        return new Intent(action, Uri.parse("package:" + getPackageName()));
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }
}
