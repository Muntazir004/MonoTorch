package com.monotorch.app;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * Turns button presses into a short token string and matches it against the enabled shortcuts.
 * U/D = volume up/down press, u/d = volume up/down hold, B = both volume keys, P = power button.
 * Has no Android imports so it can be tested on a normal computer.
 */
final class PatternEngine {

    interface Host {
        Set<String> patterns();
        long gap();
        void postDelayed(Runnable r, long ms);
        void cancel(Runnable r);
        /** A shortcut was recognised. */
        void match(String pattern);
        /** Give a swallowed press back to the system as one normal volume step. */
        void step(char key);
        void token(char token);
    }

    static final long HOLD_MS = 700;
    static final long POWER_GAP_MS = 1500;
    static final long RAMP_MS = 120;

    private final Host host;
    private final Set<Character> held = new HashSet<>();
    private String buffer = "";
    private char first;
    private boolean used;

    private final Runnable hold = this::onHold;
    private final Runnable ramp = this::onRamp;
    private final Runnable timeout = this::onTimeout;

    PatternEngine(Host host) {
        this.host = host;
    }

    void down(char key) {
        if (!held.add(key)) return;
        host.cancel(timeout);
        if (held.size() == 2) {
            host.cancel(hold);
            host.cancel(ramp);
            if (!used) {
                used = true;
                push('B');
            }
            return;
        }
        first = key;
        used = false;
        host.postDelayed(hold, HOLD_MS);
    }

    void up(char key) {
        if (!held.remove(key)) return;
        host.cancel(hold);
        host.cancel(ramp);
        if (!used) {
            used = true;
            push(key);
        }
        if (held.isEmpty() && !buffer.isEmpty()) arm();
    }

    void power() {
        host.cancel(timeout);
        push('P');
    }

    void releaseAll() {
        for (Character key : new ArrayList<>(held)) up(key);
    }

    private void onHold() {
        if (used || !held.contains(first)) return;
        used = true;
        char token = Character.toLowerCase(first);
        if (isPrefix(buffer + token, host.patterns())) {
            push(token);
        } else {
            // Not a shortcut: behave like a normal held volume key.
            flush();
            onRamp();
        }
    }

    private void onRamp() {
        if (!held.contains(first)) return;
        host.step(first);
        host.postDelayed(ramp, RAMP_MS);
    }

    private void push(char token) {
        host.token(token);
        Set<String> patterns = host.patterns();
        String s = buffer + token;
        while (!s.isEmpty() && !isPrefix(s, patterns)) {
            replay(s.charAt(0));
            s = s.substring(1);
        }
        buffer = s;
        if (s.isEmpty()) return;
        if (patterns.contains(s) && !hasLonger(s, patterns)) {
            fire();
            return;
        }
        if (held.isEmpty()) arm();
    }

    private void arm() {
        host.cancel(timeout);
        long wait = host.gap();
        if (buffer.endsWith("P") || isPrefix(buffer + 'P', host.patterns())) {
            wait = Math.max(wait, POWER_GAP_MS);
        }
        host.postDelayed(timeout, wait);
    }

    private void onTimeout() {
        if (host.patterns().contains(buffer)) fire();
        else flush();
    }

    private void fire() {
        String match = buffer;
        buffer = "";
        host.cancel(timeout);
        host.match(match);
    }

    private void flush() {
        host.cancel(timeout);
        String s = buffer;
        buffer = "";
        for (int i = 0; i < s.length(); i++) replay(s.charAt(i));
    }

    private void replay(char t) {
        if (t == 'U' || t == 'u') host.step('U');
        else if (t == 'D' || t == 'd') host.step('D');
    }

    static boolean isPrefix(String s, Set<String> patterns) {
        for (String p : patterns) if (p.startsWith(s)) return true;
        return false;
    }

    static boolean hasLonger(String s, Set<String> patterns) {
        for (String p : patterns) if (p.length() > s.length() && p.startsWith(s)) return true;
        return false;
    }

    static boolean usesKey(Set<String> patterns, char key) {
        for (String p : patterns) {
            if (p.indexOf(key) >= 0 || p.indexOf(Character.toLowerCase(key)) >= 0
                    || p.indexOf('B') >= 0) return true;
        }
        return false;
    }

    static boolean usesVolume(Set<String> patterns) {
        for (String p : patterns) {
            for (int i = 0; i < p.length(); i++) if (p.charAt(i) != 'P') return true;
        }
        return false;
    }

    static String describe(String pattern) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++) {
            if (i > 0) out.append(" → ");
            switch (pattern.charAt(i)) {
                case 'U': out.append("Vol+"); break;
                case 'D': out.append("Vol−"); break;
                case 'u': out.append("Hold Vol+"); break;
                case 'd': out.append("Hold Vol−"); break;
                case 'B': out.append("Both Vol"); break;
                default: out.append("Power"); break;
            }
        }
        return out.toString();
    }
}
