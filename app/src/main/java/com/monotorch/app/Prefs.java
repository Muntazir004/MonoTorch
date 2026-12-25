package com.monotorch.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** All saved settings. The app, widget and shortcut each keep their own light profile. */
final class Prefs {
    static final String APP = "app";
    static final String WIDGET = "widget";
    static final String SHORTCUT = "shortcut";

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("monotorch", Context.MODE_PRIVATE);
    }

    Profile profile(String name) {
        Profile p = new Profile();
        p.mode = sp.getInt(name + ".mode", Profile.STEADY);
        p.speed = sp.getInt(name + ".speed", 5);
        p.level = sp.getInt(name + ".level", 10);
        return p;
    }

    void save(String name, Profile p) {
        sp.edit()
                .putInt(name + ".mode", p.mode)
                .putInt(name + ".speed", p.speed)
                .putInt(name + ".level", p.level)
                .apply();
    }

    boolean get(String key, boolean def) {
        return sp.getBoolean(key, def);
    }

    void put(String key, boolean value) {
        sp.edit().putBoolean(key, value).apply();
    }

    int get(String key, int def) {
        return sp.getInt(key, def);
    }

    void put(String key, int value) {
        sp.edit().putInt(key, value).apply();
    }

    String custom() {
        return sp.getString("custom", "");
    }

    void setCustom(String pattern) {
        sp.edit().putString("custom", pattern).apply();
    }

    Set<String> triggers() {
        Set<String> defaults = new HashSet<>(Arrays.asList("B", "PPP"));
        return new HashSet<>(sp.getStringSet("triggers", defaults));
    }

    void setTrigger(String pattern, boolean enabled) {
        Set<String> t = triggers();
        if (enabled) t.add(pattern);
        else t.remove(pattern);
        sp.edit().putStringSet("triggers", t).apply();
    }

    /** Ticked presets plus the custom combination. */
    Set<String> activePatterns() {
        Set<String> t = triggers();
        String c = custom();
        if (!c.isEmpty()) t.add(c);
        return t;
    }
}
