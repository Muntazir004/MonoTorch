package com.monotorch.app;

import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.LockSupport;

/** The only class that touches the flash LED. */
final class TorchEngine {
    private static TorchEngine instance;

    static synchronized TorchEngine get(Context c) {
        if (instance == null) instance = new TorchEngine(c.getApplicationContext());
        return instance;
    }

    private final Context app;
    private final CameraManager camera;
    private final Prefs prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PowerManager.WakeLock wakeLock;
    private final Object hardware = new Object();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final Runnable autoOff = this::turnOff;

    private String cameraId;
    private int maxStrength = 1;
    private volatile boolean on;
    private volatile int generation;
    private volatile float measuredRate;
    private volatile boolean reportedLit;
    private volatile String error;
    private String source = Prefs.APP;
    private Profile live;
    private Thread worker;

    private TorchEngine(Context c) {
        app = c;
        camera = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
        prefs = new Prefs(c);
        live = prefs.profile(source);
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MonoTorch:light");
        wakeLock.setReferenceCounted(false);
        findFlash();
        if (cameraId != null) {
            camera.registerTorchCallback(new CameraManager.TorchCallback() {
                @Override
                public void onTorchModeChanged(String id, boolean enabled) {
                    if (!id.equals(cameraId)) return;
                    reportedLit = enabled;
                    // Another app (or the system tile) switched a steady light off.
                    if (!enabled && on && live.mode == Profile.STEADY) main.postDelayed(() -> {
                        if (on && !reportedLit && live.mode == Profile.STEADY) turnOff();
                    }, 400);
                }
            }, main);
        }
    }

    private void findFlash() {
        try {
            for (String id : camera.getCameraIdList()) {
                CameraCharacteristics info = camera.getCameraCharacteristics(id);
                Boolean flash = info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = info.get(CameraCharacteristics.LENS_FACING);
                if (flash != null && flash && facing != null
                        && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    cameraId = id;
                    if (Build.VERSION.SDK_INT >= 33) {
                        Integer max = info.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);
                        if (max != null) maxStrength = max;
                    }
                    return;
                }
            }
        } catch (Exception e) {
            error = "Cannot access the flash: " + e.getMessage();
        }
    }

    boolean isOn() {
        return on;
    }

    synchronized Profile live() {
        return live.copy();
    }

    synchronized String source() {
        return source;
    }

    int maxStrength() {
        return maxStrength;
    }

    float measuredRate() {
        return measuredRate;
    }

    String error() {
        return error;
    }

    void addListener(Runnable r) {
        listeners.add(r);
    }

    void removeListener(Runnable r) {
        listeners.remove(r);
    }

    synchronized void toggle(String from) {
        if (on) turnOff();
        else turnOn(from);
    }

    synchronized void turnOn(String from) {
        source = from;
        live = prefs.profile(from);
        begin();
    }

    synchronized void turnOff() {
        main.removeCallbacks(autoOff);
        on = false;
        measuredRate = 0;
        synchronized (hardware) {
            generation++;
            if (cameraId != null) {
                try {
                    camera.setTorchMode(cameraId, false);
                } catch (Exception ignored) {
                    // Camera in use: the LED is already off for us.
                }
            }
        }
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        if (wakeLock.isHeld()) wakeLock.release();
        changed();
    }

    /** A saved profile was edited: apply it straight away if it is the one in use. */
    synchronized void apply(String name) {
        if (name.equals(Prefs.APP)) source = name;
        else if (!name.equals(source)) return;
        live = prefs.profile(name);
        if (on) begin();
        else changed();
    }

    /** Controls in the notification banner. */
    synchronized void adjust(int levelStep, int speedStep, boolean nextMode) {
        Profile p = on ? live.copy() : prefs.profile(source);
        p.level = Math.max(1, Math.min(10, p.level + levelStep));
        p.speed = Math.max(1, Math.min(100, p.speed + speedStep));
        if (nextMode) p.mode = (p.mode + 1) % Profile.MODES.length;
        prefs.save(source, p);
        live = p;
        if (on) begin();
        else changed();
    }

    private void begin() {
        if (cameraId == null) {
            error = "No flash found";
            changed();
            return;
        }
        error = null;
        final int gen;
        synchronized (hardware) {
            gen = ++generation;
        }
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        on = true;
        measuredRate = 0;

        int minutes = prefs.get("autoOff", 0);
        main.removeCallbacks(autoOff);
        if (minutes > 0) main.postDelayed(autoOff, minutes * 60000L);

        boolean pattern = live.mode != Profile.STEADY;
        if (pattern || minutes > 0) wakeLock.acquire(4 * 60 * 60 * 1000L);
        else if (wakeLock.isHeld()) wakeLock.release();

        if (pattern) {
            final Profile p = live.copy();
            worker = new Thread(() -> run(p, gen), "torch");
            worker.setPriority(Thread.MAX_PRIORITY);
            worker.start();
        } else if (!write(gen, true, live.level)) {
            on = false;
            if (wakeLock.isHeld()) wakeLock.release();
        }
        changed();
    }

    private boolean write(int gen, boolean lit, int level) {
        synchronized (hardware) {
            if (gen != generation) return false;
            try {
                if (lit && Build.VERSION.SDK_INT >= 33 && maxStrength > 1) {
                    int strength = 1 + Math.round((level - 1) * (maxStrength - 1) / 9f);
                    camera.turnOnTorchWithStrengthLevel(cameraId, strength);
                } else {
                    camera.setTorchMode(cameraId, lit);
                }
                return true;
            } catch (CameraAccessException | RuntimeException e) {
                error = "Flash is busy (close the camera app)";
                return false;
            }
        }
    }

    /** On/off durations in microseconds, starting with "on". */
    private static long[] steps(Profile p) {
        if (p.mode == Profile.SOS) {
            int[] units = {1, 1, 1, 1, 1, 3, 3, 1, 3, 1, 3, 3, 1, 1, 1, 1, 1, 7};
            long[] out = new long[units.length];
            for (int i = 0; i < units.length; i++) out[i] = units[i] * 200000L;
            return out;
        }
        if (p.mode == Profile.DOUBLE) return new long[]{60000, 90000, 60000, 600000};
        long half = 500000L / p.speed;
        return new long[]{half, half};
    }

    private void run(Profile p, int gen) {
        long[] steps = steps(p);
        long next = System.nanoTime();
        long windowStart = next;
        int flashes = 0;
        for (int i = 0; gen == generation; i++) {
            boolean lit = i % 2 == 0;
            if (!write(gen, lit, p.level)) {
                if (gen == generation) main.post(() -> {
                    if (gen == generation) turnOff();
                });
                return;
            }
            if (lit) flashes++;
            long now = System.nanoTime();
            if (now - windowStart >= 1000000000L) {
                measuredRate = flashes * 1e9f / (now - windowStart);
                flashes = 0;
                windowStart = now;
            }
            next += steps[i % steps.length] * 1000L;
            // The LED cannot go faster than the camera service allows; never try to catch up.
            if (next < System.nanoTime()) next = System.nanoTime() + 1000000L;
            long wait;
            while (gen == generation && (wait = next - System.nanoTime()) > 0) {
                LockSupport.parkNanos(wait);
            }
        }
    }

    private void changed() {
        main.post(() -> {
            TorchService.sync(app);
            TorchWidget.refresh(app);
            TorchTileService.refresh(app);
            for (Runnable r : listeners) r.run();
        });
    }
}
