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
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/**
 * The moving wave at the top. It shows the chosen shape, slowed right down so
 * it can be seen: more cycles fit across for higher notes, and the height
 * follows the volume. It scrolls while playing and rests, dimmed, when stopped.
 */
public class WaveView extends View {

    /** Cycles per second the drawing scrolls at while playing. */
    private static final float SCROLL_HZ = 0.6f;

    private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private int wave = Tone.SINE;
    private double cycles = 3;
    private float volume = 0.5f;
    private boolean playing;

    private double phase;       // cycles scrolled so far
    private float level;        // 0 = stopped look, 1 = playing look (eased)
    private float shownCycles = -1;
    private long lastFrame;

    public WaveView(Context c, AttributeSet a) {
        super(c, a);
        float d = getResources().getDisplayMetrics().density;
        int color = c.getColor(R.color.wave);
        wavePaint.setColor(color);
        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeWidth(3 * d);
        wavePaint.setStrokeJoin(Paint.Join.ROUND);
        wavePaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.set(wavePaint);
        glowPaint.setStrokeWidth(9 * d);
        glowPaint.setAlpha(50);
        axisPaint.setColor(c.getColor(R.color.grid));
        axisPaint.setStrokeWidth(1 * d);
    }

    void setWave(int w) {
        wave = w;
        invalidate();
    }

    void setFrequency(double hz) {
        // 1 Hz shows one cycle across; 22 kHz shows twelve
        cycles = 1 + 11 * FreqScale.logPosition(hz);
        if (shownCycles < 0) shownCycles = (float) cycles;
        invalidate();
    }

    void setVolume(int percent) {
        volume = percent / 100f;
        invalidate();
    }

    void setPlaying(boolean p) {
        if (p == playing) return;
        playing = p;
        lastFrame = 0;
        invalidate();
    }

    /** Jump straight to the resting/playing look (no easing), for still renders. */
    void settle() {
        level = playing ? 1 : 0;
        shownCycles = (float) cycles;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;

        float target = playing ? 1 : 0;
        level += (target - level) * Math.min(1, dt * 8);
        if (Math.abs(target - level) < 0.002f) level = target;
        if (shownCycles < 0) shownCycles = (float) cycles;
        shownCycles += (float) ((cycles - shownCycles) * Math.min(1, dt * 10));
        if (Math.abs(cycles - shownCycles) < 0.001) shownCycles = (float) cycles;
        phase += SCROLL_HZ * dt * level;
        if (phase > 1000) phase -= 1000;

        int w = getWidth() - getPaddingLeft() - getPaddingRight();
        int h = getHeight() - getPaddingTop() - getPaddingBottom();
        if (w <= 0 || h <= 0) return;
        float left = getPaddingLeft(), mid = getPaddingTop() + h / 2f;
        float d = getResources().getDisplayMetrics().density;
        float maxAmp = h / 2f - 8 * d;
        // the height shows the volume; even at 0% leave a hint of the shape
        float amp = maxAmp * (0.12f + 0.88f * volume) * (0.55f + 0.45f * level);

        canvas.drawLine(left, mid, left + w, mid, axisPaint);

        path.rewind();
        int stepPx = Math.max(1, Math.round(d));
        for (int x = 0; x <= w; x += stepPx) {
            double t = (double) x / w * shownCycles - phase;
            t -= Math.floor(t);
            // a drawing, not audio: no band-limiting, crisp edges
            float y = mid - (float) (Tone.shape(wave, t, 0) / (wave == Tone.SQUARE ? Tone.SQUARE_LEVEL : 1)) * amp;
            if (x == 0) path.moveTo(left + x, y);
            else path.lineTo(left + x, y);
        }
        int alpha = Math.round(255 * (0.45f + 0.55f * level));
        wavePaint.setAlpha(alpha);
        glowPaint.setAlpha(Math.round(60 * level));
        if (level > 0.01f) canvas.drawPath(path, glowPaint);
        canvas.drawPath(path, wavePaint);

        if (playing || level != target || shownCycles != cycles) postInvalidateOnAnimation();
    }
}
