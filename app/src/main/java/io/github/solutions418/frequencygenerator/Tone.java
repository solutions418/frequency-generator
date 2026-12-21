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

/**
 * The oscillator. Pure Java so it can be tested off the phone.
 *
 * <p>The audio thread calls {@link #render}; the UI thread changes the
 * frequency, wave and volume through the setters at any time. Nothing jumps:
 * <ul>
 *   <li>start and stop fade in and out (no click or pop),</li>
 *   <li>the phase carries on when the frequency changes, and the frequency
 *       glides to the new value over a few milliseconds,</li>
 *   <li>volume changes are smoothed,</li>
 *   <li>switching wave cross-fades from the old shape to the new one.</li>
 * </ul>
 * Square and sawtooth edges are band-limited (PolyBLEP) so high notes don't
 * alias into a mess of other tones.
 */
final class Tone {

    static final int SINE = 0, SQUARE = 1, TRIANGLE = 2, SAWTOOTH = 3;
    static final int WAVE_COUNT = 4;

    /** Fade in/out time on Play and Stop. */
    static final double FADE_SECONDS = 0.05;
    /** Time constant of the frequency glide and volume smoothing. */
    static final double GLIDE_SECONDS = 0.012;
    /** Wave switch cross-fade time. */
    static final double XFADE_SECONDS = 0.03;
    /** Peak level at 100% volume, a little under full scale. */
    static final float MAX_LEVEL = 0.89f;
    /** A square wave is much louder than a sine of the same peak; bring it to the same loudness. */
    static final double SQUARE_LEVEL = 0.7071;

    final int sampleRate;

    // set from the UI thread
    private volatile double targetFreq = 440;
    private volatile int wave = SINE;
    private volatile float volume = 0.25f; // amplitude 0..1
    private volatile boolean on;
    private volatile boolean restart;

    // audio thread state
    private double logFreq = Math.log(440);
    private double phase;          // 0..1
    private volatile double env;   // 0..1 play/stop envelope (read by start())
    private double vol = -1;       // smoothed volume
    private int curWave = SINE, oldWave = -1;
    private double xfade = 1;      // weight of curWave while cross-fading

    private final double envStep, glideK, xfadeStep;

    Tone(int sampleRate) {
        this.sampleRate = sampleRate;
        envStep = 1.0 / (sampleRate * FADE_SECONDS);
        glideK = 1 - Math.exp(-1.0 / (sampleRate * GLIDE_SECONDS));
        xfadeStep = 1.0 / (sampleRate * XFADE_SECONDS);
    }

    void setFrequency(double hz) {
        targetFreq = Math.max(1, Math.min(hz, sampleRate * 0.499));
    }

    double getFrequency() {
        return targetFreq;
    }

    void setWave(int w) {
        wave = Math.max(0, Math.min(WAVE_COUNT - 1, w));
    }

    int getWave() {
        return wave;
    }

    /** Volume 0..1 as a slider position; the level follows a squared curve so the slider feels even. */
    void setVolume(double v) {
        v = Math.max(0, Math.min(1, v));
        volume = (float) (v * v);
    }

    /** Fade in. If it was silent the tone starts at the set frequency (no glide from the last one). */
    void start() {
        if (!on && env == 0) restart = true;
        on = true;
    }

    /** Fade out. */
    void stop() {
        on = false;
    }

    boolean isOn() {
        return on;
    }

    /** True once a stop has fully faded out. Only meaningful on the audio thread. */
    boolean isSilent() {
        return !on && env == 0;
    }

    void render(float[] out, int n) {
        if (restart) {
            restart = false;
            logFreq = Math.log(targetFreq);
            phase = 0;
            curWave = wave;
            oldWave = -1;
            xfade = 1;
        }
        double logTarget = Math.log(targetFreq);
        double volTarget = volume;
        if (vol < 0) vol = volTarget;
        boolean gate = on;
        int w = wave;
        for (int i = 0; i < n; i++) {
            if (w != curWave) {
                // start a cross-fade from whatever is sounding now
                oldWave = xfade < 0.5 && oldWave >= 0 ? oldWave : curWave;
                curWave = w;
                xfade = 0;
            }
            logFreq += (logTarget - logFreq) * glideK;
            vol += (volTarget - vol) * glideK;
            if (gate) env = Math.min(1, env + envStep);
            else env = Math.max(0, env - envStep);

            double dt = Math.exp(logFreq) / sampleRate;
            double s = shape(curWave, phase, dt);
            if (xfade < 1) {
                s = s * xfade + shape(oldWave, phase, dt) * (1 - xfade);
                xfade = Math.min(1, xfade + xfadeStep);
            }
            // smoothstep the envelope: gentle at both ends
            double e = env * env * (3 - 2 * env);
            out[i] = (float) (s * e * vol * MAX_LEVEL);

            phase += dt;
            if (phase >= 1) phase -= 1;
        }
    }

    /**
     * One sample of the wave at the given phase (0..1), lined up with a sine
     * (zero and rising at phase 0) so cross-fades don't cancel out.
     */
    static double shape(int wave, double t, double dt) {
        switch (wave) {
            case SQUARE: {
                double s = t < 0.5 ? 1 : -1;
                s += polyBlep(t, dt);
                s -= polyBlep(frac(t + 0.5), dt);
                return s * SQUARE_LEVEL;
            }
            case TRIANGLE: {
                double u = frac(t + 0.25);
                return 1 - 4 * Math.abs(u - 0.5);
            }
            case SAWTOOTH: {
                double u = frac(t + 0.5);
                return 2 * u - 1 - polyBlep(u, dt);
            }
            default:
                return Math.sin(2 * Math.PI * t);
        }
    }

    private static double frac(double x) {
        return x - Math.floor(x);
    }

    /** Polynomial band-limited step correction around a jump at phase 0. */
    static double polyBlep(double t, double dt) {
        if (dt <= 0) return 0;
        if (t < dt) {
            t /= dt;
            return t + t - t * t - 1;
        } else if (t > 1 - dt) {
            t = (t - 1) / dt;
            return t * t + t + t + 1;
        }
        return 0;
    }
}
