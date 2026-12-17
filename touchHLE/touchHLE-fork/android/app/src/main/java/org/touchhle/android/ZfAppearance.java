/* This Source Code Form is subject to the Mozilla Public License, v. 2.0. */
package org.touchhle.android;

import android.content.SharedPreferences;
import android.graphics.Color;

/** Manager preferences belong to the launcher, independently of the active game. */
final class ZfAppearance {
    static final String ASTRA = "astra", LIGHT = "light", DARK = "dark", SYSTEM = "system";
    // Preset indices are shared with older installations. Append new colors.
    static final String[] NAMES = {"豆沙粉", "珊瑚红", "琥珀橙", "青绿", "湖蓝", "丁香紫", "石墨灰", "薄荷绿"};
    static final int[] COLORS = {0xffb57b98, 0xffcb705d, 0xffb57732, 0xff469782, 0xff568eb5, 0xff7957a7, 0xff75818d, 0xff74e4bf};
    static final int CUSTOM = -1, MINT = 7;
    static final int GOLD = 0xffffd389;

    private final SharedPreferences prefs;
    String mode;
    int choice, custom;

    ZfAppearance(SharedPreferences prefs) {
        this.prefs = prefs;
        mode = prefs.getString("appearance_mode", ASTRA);
        if (!prefs.contains("appearance_mode") && prefs.contains("night_mode"))
            mode = prefs.getBoolean("night_mode", true) ? DARK : LIGHT;
        int defaultChoice = ASTRA.equals(mode) ? MINT : 0;
        choice = prefs.getInt("appearance_accent", defaultChoice);
        if (choice < CUSTOM || choice >= COLORS.length) choice = defaultChoice;
        custom = prefs.getInt("appearance_custom", COLORS[defaultChoice]) | 0xff000000;
    }

    boolean dark(boolean systemDark) {
        return ASTRA.equals(mode) || DARK.equals(mode) || (SYSTEM.equals(mode) && systemDark);
    }

    int accent() { return choice == CUSTOM ? custom : COLORS[choice]; }

    void save() {
        prefs.edit().remove("night_mode").putString("appearance_mode", mode)
            .putInt("appearance_accent", choice).putInt("appearance_custom", custom).apply();
    }

    void reset() {
        mode = ASTRA;
        choice = MINT;
        custom = COLORS[MINT];
        save();
    }

    static int mix(int start, int end, double amount) {
        double keep = 1 - amount;
        return Color.rgb((int)Math.round(keep * Color.red(start) + amount * Color.red(end)),
            (int)Math.round(keep * Color.green(start) + amount * Color.green(end)),
            (int)Math.round(keep * Color.blue(start) + amount * Color.blue(end)));
    }

    private static double linear(int value) {
        double s = value / 255.0;
        return s <= 0.04045 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    private static double luminance(int color) {
        return 0.2126 * linear(Color.red(color)) + 0.7152 * linear(Color.green(color)) + 0.0722 * linear(Color.blue(color));
    }

    static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    static int foreground(int background) {
        return contrast(Color.BLACK, background) > contrast(Color.WHITE, background) ? Color.BLACK : Color.WHITE;
    }

    static int readableAccent(int color, int background) {
        int target = foreground(background), adjusted = color;
        for (int step = 1; contrast(adjusted, background) < 4.5; step++)
            adjusted = mix(color, target, step / 20.0);
        return adjusted;
    }

    static final class Palette {
        final boolean dark, astra;
        final int accent, onAccent, accentText, ink, muted, background, surface, soft, line;

        Palette(int accent, boolean dark) {
            this(accent, dark, false);
        }

        Palette(int accent, boolean dark, boolean astra) {
            this.dark = dark;
            this.astra = astra;
            this.accent = accent;
            onAccent = foreground(accent);
            if (astra) {
                background = 0xff0c1d21;
                surface = 0xff152c30;
                line = 0xff345154;
                ink = 0xfff2f9f5;
                muted = 0xffafc9c5;
            } else {
                background = mix(dark ? 0xff1d1d20 : 0xfffaf9fa, accent, dark ? 0.05 : 0.04);
                surface = mix(dark ? 0xff272629 : Color.WHITE, accent, dark ? 0.05 : 0.01);
                line = mix(dark ? 0xff49454a : 0xffdedade, accent, 0.20);
                ink = dark ? 0xfff7f3f6 : 0xff272328;
                muted = dark ? 0xffc8c0c5 : 0xff625a60;
            }
            soft = mix(surface, accent, dark ? 0.17 : 0.12);
            int leastContrasting = background;
            int neutralText = dark ? Color.WHITE : Color.BLACK;
            for (int base : new int[]{surface, soft}) {
                if (contrast(neutralText, base) < contrast(neutralText, leastContrasting)) leastContrasting = base;
            }
            accentText = readableAccent(accent, leastContrasting);
        }
    }
}
