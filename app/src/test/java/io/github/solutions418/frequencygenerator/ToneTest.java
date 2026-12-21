package io.github.solutions418.frequencygenerator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ToneTest {

    private static final int RATE = 48000;

    private static float[] run(Tone t, int n) {
        float[] out = new float[n];
        // render in audio-sized chunks, like the service does
        float[] buf = new float[240];
        for (int i = 0; i < n; i += buf.length) {
            int m = Math.min(buf.length, n - i);
            t.render(buf, m);
            System.arraycopy(buf, 0, out, i, m);
        }
        return out;
    }

    private static float maxJump(float[] a, int from, int to) {
        float m = 0;
        for (int i = Math.max(1, from); i < to; i++) m = Math.max(m, Math.abs(a[i] - a[i - 1]));
        return m;
    }

    private static float peak(float[] a, int from, int to) {
        float m = 0;
        for (int i = from; i < to; i++) m = Math.max(m, Math.abs(a[i]));
        return m;
    }

    private static Tone tone(double hz, int wave, double vol) {
        Tone t = new Tone(RATE);
        t.setFrequency(hz);
        t.setWave(wave);
        t.setVolume(vol);
        return t;
    }

    @Test
    public void silentUntilStarted() {
        Tone t = tone(440, Tone.SINE, 1);
        float[] a = run(t, 4800);
        assertEquals(0, peak(a, 0, a.length), 0);
        assertTrue(t.isSilent());
    }

    @Test
    public void sineIsTheRightFrequency() {
        for (double hz : new double[]{1, 50, 440, 1000, 15000}) {
            Tone t = tone(hz, Tone.SINE, 1);
            t.start();
            int n = RATE * 2;
            float[] a = run(t, n);
            // count rising zero crossings over the second second (after the fade)
            int crossings = 0;
            for (int i = RATE + 1; i < n; i++) if (a[i - 1] < 0 && a[i] >= 0) crossings++;
            assertEquals("at " + hz, hz, crossings, Math.max(1, hz * 0.002));
        }
    }

    @Test
    public void fullVolumePeakIsJustUnderFullScale() {
        Tone t = tone(1000, Tone.SINE, 1);
        t.start();
        float[] a = run(t, RATE / 2);
        assertEquals(Tone.MAX_LEVEL, peak(a, RATE / 4, a.length), 0.01);
    }

    @Test
    public void volumeIsSquaredCurve() {
        Tone t = tone(1000, Tone.SINE, 0.5);
        t.start();
        float[] a = run(t, RATE / 2);
        assertEquals(Tone.MAX_LEVEL * 0.25, peak(a, RATE / 4, a.length), 0.01);
    }

    @Test
    public void startFadesInWithoutAClick() {
        Tone t = tone(1000, Tone.SQUARE, 1);
        t.start();
        float[] a = run(t, RATE / 4);
        assertTrue(Math.abs(a[0]) < 1e-4);
        int fade = (int) (RATE * Tone.FADE_SECONDS);
        // still quiet a little way in, full by the end of the fade
        assertTrue(peak(a, 0, fade / 10) < 0.05);
        assertTrue(peak(a, fade + 10, fade + 200) > 0.6);
    }

    @Test
    public void stopFadesOutWithoutAClick() {
        Tone t = tone(200, Tone.SINE, 1);
        t.start();
        run(t, RATE / 4);
        t.stop();
        float[] a = run(t, RATE / 4);
        int fade = (int) (RATE * Tone.FADE_SECONDS);
        // a 200 Hz sine at this level moves at most 2*pi*200/48000*0.89 per sample
        float smooth = (float) (2 * Math.PI * 200 / RATE * Tone.MAX_LEVEL) * 1.1f;
        assertTrue(maxJump(a, 0, a.length) <= smooth);
        assertEquals(0, peak(a, fade + 1, a.length), 0);
        assertTrue(t.isSilent());
        assertFalse(t.isOn());
    }

    @Test
    public void restartAfterStopIsClean() {
        Tone t = tone(440, Tone.SINE, 1);
        t.start();
        run(t, RATE / 4);
        t.stop();
        run(t, RATE / 4);
        t.setFrequency(5000);
        t.start();
        float[] a = run(t, RATE / 2);
        assertTrue(Math.abs(a[0]) < 1e-4);
        int crossings = 0;
        for (int i = RATE / 4 + 1; i < a.length; i++) if (a[i - 1] < 0 && a[i] >= 0) crossings++;
        // started straight at 5 kHz, no glide up from 440
        assertEquals(1250, crossings, 3);
    }

    @Test
    public void frequencyChangesGlideWithoutJumps() {
        Tone t = tone(100, Tone.SINE, 1);
        t.start();
        run(t, RATE / 4);
        t.setFrequency(200);
        float[] a = run(t, RATE / 4);
        float smooth = (float) (2 * Math.PI * 200 / RATE * Tone.MAX_LEVEL) * 1.1f;
        assertTrue(maxJump(a, 0, a.length) <= smooth);
    }

    @Test
    public void waveSwitchCrossFades() {
        Tone t = tone(100, Tone.SINE, 1);
        t.start();
        run(t, RATE / 4 + 120); // a quarter of the way through a cycle: sine at its top
        t.setWave(Tone.SQUARE);
        float[] a = run(t, 100);
        // a hard switch from a sine at its top (0.89) to a square (0.63) would jump by 0.26
        assertTrue("jump " + maxJump(a, 0, a.length), maxJump(a, 0, a.length) < 0.02);
        assertEquals(Tone.SQUARE, t.getWave());
    }

    @Test
    public void shapesStayInRange() {
        for (int w = 0; w < Tone.WAVE_COUNT; w++) {
            for (double hz : new double[]{20, 1000, 10000, 22000}) {
                Tone t = tone(hz, w, 1);
                t.start();
                float[] a = run(t, RATE / 2);
                float p = peak(a, 0, a.length);
                assertTrue("wave " + w + " at " + hz + " peak " + p, p <= 1.0f && !Float.isNaN(p));
            }
        }
        // shapes line up with a sine: zero at phase 0, top at a quarter (the square at its level)
        assertEquals(1, Tone.shape(Tone.TRIANGLE, 0.25, 0), 1e-9);
        assertEquals(0, Tone.shape(Tone.TRIANGLE, 0, 0), 1e-9);
        assertEquals(0, Tone.shape(Tone.SAWTOOTH, 0, 0), 1e-9);
        assertEquals(Tone.SQUARE_LEVEL, Tone.shape(Tone.SQUARE, 0.25, 0), 1e-9);
    }

    @Test
    public void frequencyIsKeptBelowNyquist() {
        Tone t = new Tone(44100);
        t.setFrequency(22000);
        assertEquals(22000, t.getFrequency(), 0);
        t.setFrequency(30000);
        assertTrue(t.getFrequency() < 22050);
        t.setFrequency(0);
        assertEquals(1, t.getFrequency(), 0);
    }
}
