package com.monotorch.app;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The hardware button shortcut.
 * Screen on (including lock screen): volume keys arrive through onKeyEvent.
 * Screen off: volume keys arrive through a media session (see ScreenOffKeys).
 * Power button: counted from screen on/off changes.
 */
public class ShortcutService extends AccessibilityService implements PatternEngine.Host {
    static ShortcutService instance;
    static boolean testing;
    static final StringBuilder LOG = new StringBuilder();
    static Runnable logListener;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<Character> consumed = new HashSet<>();
    private Prefs prefs;
    private TorchEngine torch;
    private AudioManager audio;
    private PowerManager power;
    private KeyguardManager keyguard;
    private PowerManager.WakeLock shortLock;
    private PatternEngine engine;
    private ScreenOffKeys screenOff;
    private boolean registered;

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            boolean off = Intent.ACTION_SCREEN_OFF.equals(intent.getAction());
            if (!off) screenOff.stop();
            engine.releaseAll();
            consumed.clear();
            if (!prefs.get("shortcutOn", true)) {
                screenOff.stop();
                return;
            }
            if (off) screenOff.start();
            log(off ? "Screen off" : "Screen on");
            engine.power();
        }
    };

    static void log(String line) {
        LOG.insert(0, new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + line + "\n");
        if (LOG.length() > 1500) LOG.setLength(1500);
        if (logListener != null) logListener.run();
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = new Prefs(this);
        torch = TorchEngine.get(this);
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        keyguard = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        shortLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MonoTorch:keys");
        shortLock.setReferenceCounted(false);
        engine = new PatternEngine(this);
        screenOff = new ScreenOffKeys(this, engine, handler);

        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen, filter);
        registered = true;

        if (!power.isInteractive()) screenOff.start();
        instance = this;
        TorchService.sync(this);
        log("Shortcut service is running");
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        char key = code == KeyEvent.KEYCODE_VOLUME_UP ? 'U' : 'D';
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() > 0) return consumed.contains(key);
            if (!eligible(key)) return false;
            consumed.add(key);
            shortLock.acquire(3000);
            engine.down(key);
            return true;
        }
        if (!consumed.remove(key)) return false;
        engine.up(key);
        return true;
    }

    private boolean eligible(char key) {
        if (!prefs.get("shortcutOn", true)) return false;
        if (!PatternEngine.usesKey(prefs.activePatterns(), key)) return false;
        // Leave the keys alone during calls and while ringing.
        if (audio.getMode() != AudioManager.MODE_NORMAL) return false;
        return testing || prefs.get("unlocked", false)
                || !power.isInteractive() || keyguard.isKeyguardLocked();
    }

    @Override
    public Set<String> patterns() {
        return prefs.activePatterns();
    }

    @Override
    public long gap() {
        return prefs.get("gap", 600);
    }

    @Override
    public void postDelayed(Runnable r, long ms) {
        handler.postDelayed(r, ms);
    }

    @Override
    public void cancel(Runnable r) {
        handler.removeCallbacks(r);
    }

    @Override
    public void token(char token) {
        shortLock.acquire(3000);
        log("Pressed: " + PatternEngine.describe(String.valueOf(token)));
    }

    @Override
    public void match(String pattern) {
        log("MATCHED " + PatternEngine.describe(pattern));
        torch.toggle(Prefs.SHORTCUT);
        if (prefs.get("vibrate", true)) vibrate();
    }

    @Override
    public void step(char key) {
        int direction = key == 'U' ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        try {
            if (power.isInteractive()) {
                audio.adjustVolume(direction, AudioManager.FLAG_SHOW_UI);
            } else if (audio.isMusicActive()) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0);
            }
        } catch (SecurityException ignored) {
            // Do Not Disturb can forbid ringer changes.
        }
    }

    private void vibrate() {
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        VibrationEffect effect = VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE);
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ACCESSIBILITY));
        } else {
            v.vibrate(effect);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Screen content is never read.
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        if (registered) unregisterReceiver(screen);
        registered = false;
        if (screenOff != null) screenOff.stop();
        instance = null;
        super.onDestroy();
    }
}
