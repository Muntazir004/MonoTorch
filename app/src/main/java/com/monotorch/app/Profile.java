package com.monotorch.app;

/** One set of light settings. */
final class Profile {
    static final int STEADY = 0;
    static final int BLINK = 1;
    static final int SOS = 2;
    static final int DOUBLE = 3;
    static final String[] MODES = {"Steady", "Blink", "SOS", "Double"};

    int mode = STEADY;
    int speed = 5;   // blinks per second, 1..100
    int level = 10;  // intensity, 1..10

    Profile copy() {
        Profile p = new Profile();
        p.mode = mode;
        p.speed = speed;
        p.level = level;
        return p;
    }

    String summary() {
        String s = MODES[mode];
        if (mode == BLINK) s += " " + speed + "/s";
        return s + " · Level " + level + "/10";
    }
}
