/*
 * Frequency Generator - a tone generator for Android.
 * Copyright (C) 2026 Mike Howell
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.solutions418.frequencygenerator;

import android.content.Context;
import android.content.SharedPreferences;

/** Everything the app remembers between runs. */
final class Prefs {

    static final String FILE = "frequency_generator";

    static final double DEFAULT_FREQ = 440;
    static final int DEFAULT_WAVE = Tone.SINE;
    static final int DEFAULT_VOLUME = 50; // percent
    static final double DEFAULT_MIN = FreqScale.ABS_MIN, DEFAULT_MAX = FreqScale.ABS_MAX;
    static final boolean DEFAULT_LOG = true;
    static final double DEFAULT_STEP = 1;

    private final SharedPreferences p;

    Prefs(Context c) {
        p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private double getD(String k, double def) {
        return p.contains(k) ? Double.longBitsToDouble(p.getLong(k, 0)) : def;
    }

    private void putD(String k, double v) {
        p.edit().putLong(k, Double.doubleToLongBits(v)).apply();
    }

    double min() {
        double v = getD("min", DEFAULT_MIN);
        return v >= FreqScale.ABS_MIN && v < FreqScale.ABS_MAX ? v : DEFAULT_MIN;
    }

    double max() {
        double v = getD("max", DEFAULT_MAX);
        return v > min() && v <= FreqScale.ABS_MAX ? v : DEFAULT_MAX;
    }

    void setRange(double min, double max) {
        p.edit().putLong("min", Double.doubleToLongBits(min))
                .putLong("max", Double.doubleToLongBits(max)).apply();
    }

    /** The last frequency, kept inside the slider range. */
    double frequency() {
        return FreqScale.clamp(getD("freq", DEFAULT_FREQ), min(), max());
    }

    void setFrequency(double f) {
        putD("freq", f);
    }

    int wave() {
        int w = p.getInt("wave", DEFAULT_WAVE);
        return w >= 0 && w < Tone.WAVE_COUNT ? w : DEFAULT_WAVE;
    }

    void setWave(int w) {
        p.edit().putInt("wave", w).apply();
    }

    int volume() {
        return Math.max(0, Math.min(100, p.getInt("volume", DEFAULT_VOLUME)));
    }

    void setVolume(int v) {
        p.edit().putInt("volume", v).apply();
    }

    boolean logScale() {
        return p.getBoolean("log", DEFAULT_LOG);
    }

    void setLogScale(boolean log) {
        p.edit().putBoolean("log", log).apply();
    }

    double step() {
        double v = getD("step", DEFAULT_STEP);
        return v >= FreqScale.MIN_STEP && v <= FreqScale.MAX_STEP ? v : DEFAULT_STEP;
    }

    void setStep(double s) {
        putD("step", s);
    }

    boolean askedNotifications() {
        return p.getBoolean("asked_notifications", false);
    }

    void setAskedNotifications() {
        p.edit().putBoolean("asked_notifications", true).apply();
    }

    void resetSettings() {
        p.edit().remove("min").remove("max").remove("log").remove("step").apply();
    }
}
