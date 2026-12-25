package com.monotorch.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.PowerManager;

import java.util.HashSet;
import java.util.Set;

/**
 * Receives volume keys while the screen is off by registering as a "remote player":
 * Android then sends volume presses to us instead of changing the phone's volume.
 */
final class ScreenOffKeys {
    private final Context context;
    private final PatternEngine engine;
    private final Handler handler;
    private final Set<Character> held = new HashSet<>();
    private final Runnable autoRelease = this::release;
    private final PowerManager.WakeLock wakeLock;
    private MediaSession session;
    private AudioTrack silence;

    ScreenOffKeys(Context context, PatternEngine engine, Handler handler) {
        this.context = context;
        this.engine = engine;
        this.handler = handler;
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MonoTorch:screenOff");
        wakeLock.setReferenceCounted(false);
    }

    void start() {
        stop();
        Prefs prefs = new Prefs(context);
        if (!prefs.get("shortcutOn", true) || !PatternEngine.usesVolume(prefs.activePatterns())) return;
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio.getMode() != AudioManager.MODE_NORMAL) return;

        session = new MediaSession(context, "MonoTorch");
        // A callback must be set, otherwise volume events are never delivered.
        session.setCallback(new MediaSession.Callback() {
        }, handler);
        session.setPlaybackState(new PlaybackState.Builder()
                .setState(PlaybackState.STATE_PLAYING, 0, 1f)
                .build());
        session.setPlaybackToRemote(new VolumeProvider(VolumeProvider.VOLUME_CONTROL_RELATIVE, 100, 50) {
            @Override
            public void onAdjustVolume(int direction) {
                handler.post(() -> adjust(direction));
            }
        });
        session.setActive(true);

        if (prefs.get("boost", true)) {
            wakeLock.acquire(12 * 60 * 60 * 1000L);
            playSilence();
        }
    }

    private void adjust(int direction) {
        if (session == null) return;
        if (direction == 0) {
            release();
            return;
        }
        char key = direction > 0 ? 'U' : 'D';
        if (held.add(key)) engine.down(key);
        handler.removeCallbacks(autoRelease);
        handler.postDelayed(autoRelease, 2500);
    }

    private void release() {
        handler.removeCallbacks(autoRelease);
        Set<Character> keys = new HashSet<>(held);
        held.clear();
        for (char key : keys) engine.up(key);
    }

    private void playSilence() {
        try {
            int rate = 8000;
            short[] quiet = new short[rate];
            silence = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(rate * 2)
                    .build();
            silence.write(quiet, 0, quiet.length);
            silence.setLoopPoints(0, rate, -1);
            silence.play();
        } catch (RuntimeException e) {
            ShortcutService.log("Screen-off boost audio failed");
        }
    }

    void stop() {
        release();
        if (session != null) {
            session.setActive(false);
            session.release();
            session = null;
        }
        if (silence != null) {
            silence.release();
            silence = null;
        }
        if (wakeLock.isHeld()) wakeLock.release();
    }
}
