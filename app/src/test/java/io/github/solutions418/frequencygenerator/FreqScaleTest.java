package io.github.solutions418.frequencygenerator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Locale;

import org.junit.Before;
import org.junit.Test;

public class FreqScaleTest {

    @Before
    public void locale() {
        Locale.setDefault(Locale.US);
    }

    @Test
    public void logEndsAndMiddle() {
        assertEquals(1, FreqScale.toFreq(0, 1, 22000, true), 1e-9);
        assertEquals(22000, FreqScale.toFreq(FreqScale.SLIDER_MAX, 1, 22000, true), 1e-6);
        // halfway on a log slider is the geometric middle
        assertEquals(Math.sqrt(22000), FreqScale.toFreq(FreqScale.SLIDER_MAX / 2, 1, 22000, true), 1e-6);
        // each decade gets the same room
        int p10 = FreqScale.toPos(10, 1, 22000, true);
        int p100 = FreqScale.toPos(100, 1, 22000, true);
        int p1000 = FreqScale.toPos(1000, 1, 22000, true);
        assertEquals(p100 - p10, p1000 - p100, 1);
    }

    @Test
    public void linear() {
        assertEquals(20, FreqScale.toFreq(0, 20, 20020, false), 1e-9);
        assertEquals(10020, FreqScale.toFreq(FreqScale.SLIDER_MAX / 2, 20, 20020, false), 1e-9);
        assertEquals(FreqScale.SLIDER_MAX / 4, FreqScale.toPos(5020, 20, 20020, false));
    }

    @Test
    public void roundTrip() {
        for (boolean log : new boolean[]{true, false}) {
            for (int pos = 0; pos <= FreqScale.SLIDER_MAX; pos += 137) {
                double f = FreqScale.toFreq(pos, 30, 15000, log);
                assertEquals(pos, FreqScale.toPos(f, 30, 15000, log));
            }
        }
        // outside the range sits at the ends
        assertEquals(0, FreqScale.toPos(5, 30, 15000, true));
        assertEquals(FreqScale.SLIDER_MAX, FreqScale.toPos(20000, 30, 15000, true));
    }

    @Test
    public void sliderRounding() {
        assertEquals(27.5, FreqScale.roundForSlider(27.4999), 1e-9);
        assertEquals(1.3, FreqScale.roundForSlider(1.26), 1e-9);
        assertEquals(441, FreqScale.roundForSlider(440.6), 1e-9);
    }

    @Test
    public void stepping() {
        assertEquals(441, FreqScale.step(440, 1, 1, 1, 22000), 0);
        assertEquals(439, FreqScale.step(440, 1, -1, 1, 22000), 0);
        assertEquals(0.3, FreqScale.step(0.2, 0.1, 1, 0.1, 22000), 0); // no 0.30000000000000004
        assertEquals(22000, FreqScale.step(21999.5, 1, 1, 1, 22000), 0);
        assertEquals(1, FreqScale.step(1, 1, -1, 1, 22000), 0);
        assertEquals(100, FreqScale.step(150, 100, -1, 100, 1000), 0);
    }

    @Test
    public void formatting() {
        assertEquals("440", FreqScale.format(440));
        assertEquals("1,000", FreqScale.format(1000));
        assertEquals("22,000", FreqScale.format(22000));
        assertEquals("27.5", FreqScale.format(27.5));
        assertEquals("0.25", FreqScale.format(0.25));
        assertEquals("1", FreqScale.format(1.0000001));
        assertEquals("1 Hz", FreqScale.label(1));
        assertEquals("22 kHz", FreqScale.label(22000));
        assertEquals("1.5 kHz", FreqScale.label(1500));
        assertEquals("500 Hz", FreqScale.label(500));
    }

    @Test
    public void parsing() {
        assertEquals(1000, FreqScale.parse("1,000"), 0);
        assertEquals(1000, FreqScale.parse(" 1 000 "), 0);
        assertEquals(27.5, FreqScale.parse("27.5"), 0);
        assertTrue(Double.isNaN(FreqScale.parse("")));
        assertTrue(Double.isNaN(FreqScale.parse("abc")));
        assertTrue(Double.isNaN(FreqScale.parse(".")));
    }

    @Test
    public void rangeChecks() {
        assertNull(FreqScale.checkRange(1, 22000));
        assertNull(FreqScale.checkRange(20, 20000));
        assertNotNull(FreqScale.checkRange(0, 22000));
        assertNotNull(FreqScale.checkRange(1, 22001));
        assertNotNull(FreqScale.checkRange(500, 500));
        assertNotNull(FreqScale.checkRange(600, 500));
        assertNotNull(FreqScale.checkRange(Double.NaN, 500));
    }
}
