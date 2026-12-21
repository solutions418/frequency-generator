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

import java.util.Locale;

/** Slider position to frequency and back (logarithmic or linear), the +/- step, and number formatting. */
final class FreqScale {

    static final double ABS_MIN = 1, ABS_MAX = 22000;
    static final double MIN_STEP = 0.1, MAX_STEP = 10000;
    /** SeekBar positions; plenty for a smooth drag on any screen. */
    static final int SLIDER_MAX = 10000;

    private FreqScale() {
    }

    static double clamp(double f, double min, double max) {
        return Math.max(min, Math.min(max, f));
    }

    static double toFreq(int pos, double min, double max, boolean log) {
        double p = Math.max(0, Math.min(SLIDER_MAX, pos)) / (double) SLIDER_MAX;
        if (log) return min * Math.pow(max / min, p);
        return min + (max - min) * p;
    }

    static int toPos(double f, double min, double max, boolean log) {
        f = clamp(f, min, max);
        double p = log ? Math.log(f / min) / Math.log(max / min) : (f - min) / (max - min);
        return (int) Math.round(p * SLIDER_MAX);
    }

    /** Where a frequency sits on 1 Hz..22 kHz, log scale, 0..1 (for the wave drawing). */
    static double logPosition(double f) {
        return Math.log(clamp(f, ABS_MIN, ABS_MAX) / ABS_MIN) / Math.log(ABS_MAX / ABS_MIN);
    }

    /** Tidy a frequency picked with the slider: 0.1 Hz steps below 100 Hz, whole hertz above. */
    static double roundForSlider(double f) {
        return f < 100 ? Math.round(f * 10) / 10.0 : Math.round(f);
    }

    /** The +/- buttons: one step up (dir 1) or down (dir -1), kept inside the range. */
    static double step(double f, double step, int dir, double min, double max) {
        double v = f + dir * step;
        v = Math.round(v * 100) / 100.0; // drop floating-point dust (0.1 + 0.2)
        return clamp(v, min, max);
    }

    /** "440", "1,000", "27.5", "0.25"; no trailing zeros. */
    static String format(double f) {
        double r = Math.round(f * 100) / 100.0;
        if (Math.abs(r - Math.rint(r)) < 1e-9) return String.format(Locale.getDefault(), "%,d", (long) Math.rint(r));
        if (Math.abs(r * 10 - Math.rint(r * 10)) < 1e-9) return String.format(Locale.getDefault(), "%,.1f", r);
        return String.format(Locale.getDefault(), "%,.2f", r);
    }

    /** Short label for the ends of the slider: "20 Hz", "1.5 kHz", "22 kHz". */
    static String label(double f) {
        if (f >= 1000) return format(Math.round(f / 100) / 10.0) + " kHz";
        return format(f) + " Hz";
    }

    /** Parse what someone typed; NaN if it isn't a number. Accepts "1,000" and "1 000". */
    static double parse(String s) {
        if (s == null) return Double.NaN;
        s = s.trim().replace(",", "").replace(" ", "").replace(" ", "");
        if (s.isEmpty()) return Double.NaN;
        try {
            double v = Double.parseDouble(s);
            return Double.isFinite(v) ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Null if min and max are a usable slider range, else a short reason. */
    static String checkRange(double min, double max) {
        if (Double.isNaN(min) || Double.isNaN(max)) return "Enter a number";
        if (min < ABS_MIN || max > ABS_MAX) return "Must be 1 to 22,000 Hz";
        if (min >= max) return "Minimum must be below maximum";
        return null;
    }
}
