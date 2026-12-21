package io.github.solutions418.frequencygenerator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/**
 * Drives the real screens off-device and writes PNGs to app/build/screenshots/.
 * (No audio comes out here; the oscillator itself is checked in ToneTest.)
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-port-xxhdpi")
public class ScreenshotTest {

    private Application app;

    @Before
    public void setUp() {
        Locale.setDefault(Locale.US);
        app = RuntimeEnvironment.getApplication();
        prefs().edit().clear().putBoolean("asked_notifications", true).commit();
    }

    private SharedPreferences prefs() {
        return RuntimeEnvironment.getApplication().getSharedPreferences(Prefs.FILE, 0);
    }

    private MainActivity start() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        return a;
    }

    private static String text(android.app.Activity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    @Test
    public void defaults() throws Exception {
        MainActivity a = start();
        assertEquals("440", text(a, R.id.frequency));
        assertEquals("Sine wave", text(a, R.id.wave_label));
        assertTrue(a.findViewById(R.id.wave_sine).isSelected());
        assertFalse(a.findViewById(R.id.wave_square).isSelected());
        assertEquals("1 Hz", text(a, R.id.min_label));
        assertEquals("22 kHz", text(a, R.id.max_label));
        assertEquals("Log · step 1 Hz", text(a, R.id.scale_label));
        assertEquals("50%", text(a, R.id.volume_text));
        SeekBar slider = a.findViewById(R.id.slider);
        assertEquals(FreqScale.toPos(440, 1, 22000, true), slider.getProgress());
        assertTrue(a.findViewById(R.id.play).isEnabled());
        assertFalse(a.findViewById(R.id.stop).isEnabled());
        a.setPlayingForTest(false);
        render(a, "main_stopped");

        a.setPlayingForTest(true);
        assertFalse(a.findViewById(R.id.play).isEnabled());
        assertTrue(a.findViewById(R.id.stop).isEnabled());
        assertEquals("Playing", text(a, R.id.play));
        render(a, "main_playing");
    }

    @Test
    public void plusMinusSliderAndTyping() throws Exception {
        MainActivity a = start();
        a.findViewById(R.id.plus).performClick();
        assertEquals("441", text(a, R.id.frequency));
        a.findViewById(R.id.minus).performClick();
        a.findViewById(R.id.minus).performClick();
        assertEquals("439", text(a, R.id.frequency));

        // drag the slider to the top
        SeekBar slider = a.findViewById(R.id.slider);
        slider.setProgress(FreqScale.SLIDER_MAX);
        shadowOf(slider).getOnSeekBarChangeListener().onProgressChanged(slider, FreqScale.SLIDER_MAX, true);
        assertEquals("22,000", text(a, R.id.frequency));
        assertFalse(a.findViewById(R.id.plus).isEnabled());

        // typed values are kept in range
        a.applyTyped("30000");
        assertEquals(22000, a.frequencyForTest(), 0);
        a.applyTyped("1,234.5");
        assertEquals("1,234.5", text(a, R.id.frequency));
        assertEquals(FreqScale.toPos(1234.5, 1, 22000, true), slider.getProgress());

        // tapping the number opens the typing box
        a.findViewById(R.id.frequency_box).performClick();
        ShadowLooper.idleMainLooper();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(d);
        assertTrue(allText(d.getWindow().getDecorView()).contains("1 to 22,000"));
        renderDialog(d, "type_frequency");
        d.dismiss();
    }

    @Test
    public void rememberedBetweenRuns() throws Exception {
        MainActivity a = start();
        a.findViewById(R.id.wave_square).performClick();
        a.findViewById(R.id.plus).performClick();
        SeekBar vol = a.findViewById(R.id.volume);
        vol.setProgress(80);
        shadowOf(vol).getOnSeekBarChangeListener().onProgressChanged(vol, 80, true);
        assertTrue(a.findViewById(R.id.wave_square).isSelected());

        MainActivity b = start();
        assertEquals("441", text(b, R.id.frequency));
        assertTrue(b.findViewById(R.id.wave_square).isSelected());
        assertEquals("Square wave", text(b, R.id.wave_label));
        assertEquals("80%", text(b, R.id.volume_text));
        assertEquals(80, ((SeekBar) b.findViewById(R.id.volume)).getProgress());
        b.setPlayingForTest(true);
        render(b, "main_square");
        b.findViewById(R.id.wave_triangle).performClick();
        b.setPlayingForTest(true);
        render(b, "main_triangle");
        b.findViewById(R.id.wave_saw).performClick();
        b.setPlayingForTest(true);
        render(b, "main_sawtooth");
    }

    @Test
    public void settingsChangeTheSlider() throws Exception {
        ActivityController<SettingsActivity> c = Robolectric.buildActivity(SettingsActivity.class).setup();
        SettingsActivity s = c.get();
        EditText min = s.findViewById(R.id.min_edit), max = s.findViewById(R.id.max_edit),
                step = s.findViewById(R.id.step_edit);
        assertEquals("1", min.getText().toString());
        assertEquals("22000", max.getText().toString());
        assertEquals("1", step.getText().toString());
        assertTrue(s.findViewById(R.id.scale_log).isSelected());
        render(s, "settings");

        min.setText("100");
        max.setText("5000");
        s.findViewById(R.id.scale_linear).performClick();
        step.setText("10");
        assertTrue(s.findViewById(R.id.scale_linear).isSelected());
        Prefs p = new Prefs(app);
        assertEquals(100, p.min(), 0);
        assertEquals(5000, p.max(), 0);
        assertFalse(p.logScale());
        assertEquals(10, p.step(), 0);

        // something invalid is shown and not saved
        max.setText("50");
        assertEquals(View.VISIBLE, s.findViewById(R.id.range_error).getVisibility());
        assertEquals("Minimum must be below maximum", text(s, R.id.range_error));
        assertEquals(5000, p.max(), 0);
        max.setText("30000");
        assertEquals("Must be 1 to 22,000 Hz", text(s, R.id.range_error));
        step.setText("0");
        assertEquals(View.VISIBLE, s.findViewById(R.id.step_error).getVisibility());
        render(s, "settings_errors");
        max.setText("5000");
        step.setText("10");
        assertEquals(View.GONE, s.findViewById(R.id.range_error).getVisibility());

        // the main screen follows
        MainActivity a = start();
        assertEquals("100 Hz", text(a, R.id.min_label));
        assertEquals("5 kHz", text(a, R.id.max_label));
        assertEquals("Linear · step 10 Hz", text(a, R.id.scale_label));
        assertEquals("440", text(a, R.id.frequency));
        a.findViewById(R.id.plus).performClick();
        assertEquals("450", text(a, R.id.frequency));
        SeekBar slider = a.findViewById(R.id.slider);
        assertEquals(FreqScale.toPos(450, 100, 5000, false), slider.getProgress());
        a.setPlayingForTest(false);
        render(a, "main_linear");

        // a narrower range pulls the frequency in
        p.setRange(1000, 2000);
        MainActivity b = start();
        assertEquals("1,000", text(b, R.id.frequency));

        // reset
        s.findViewById(R.id.reset).performClick();
        assertEquals("1", min.getText().toString());
        assertEquals("22000", max.getText().toString());
        assertTrue(p.logScale());
        assertEquals(1, p.step(), 0);
    }

    @Test
    public void playStartsTheServiceInTheForeground() {
        MainActivity a = start();
        a.findViewById(R.id.play).performClick();
        Intent started = shadowOf(app).getNextStartedService();
        while (started != null && started.getAction() == null) started = shadowOf(app).getNextStartedService();
        assertNotNull(started);
        assertEquals(ToneService.ACTION_PLAY, started.getAction());
        assertTrue(a.findViewById(R.id.stop).isEnabled());
    }

    @Test
    public void serviceNotificationHasStopThenPlay() throws Exception {
        prefs().edit().putLong("freq", Double.doubleToLongBits(1000)).putInt("wave", Tone.TRIANGLE).commit();
        ToneService svc = Robolectric.buildService(ToneService.class).create().get();
        ToneService.uiVisible = false;
        svc.onStartCommand(new Intent(app, ToneService.class).setAction(ToneService.ACTION_PLAY), 0, 1);
        assertTrue(svc.isPlaying());
        assertTrue(svc.toneForTest().isOn());
        Notification n = shadowOf(svc).getLastForegroundNotification();
        assertNotNull(n);
        assertEquals("1,000 Hz · Triangle", n.extras.getString(Notification.EXTRA_TITLE));
        assertEquals(1, n.actions.length);
        assertEquals("Stop", n.actions[0].title.toString());
        assertTrue((n.flags & Notification.FLAG_ONGOING_EVENT) != 0);

        // Stop from the notification while the app is in the background: the icon stays, with Play
        svc.onStartCommand(new Intent(app, ToneService.class).setAction(ToneService.ACTION_STOP), 0, 2);
        assertFalse(svc.isPlaying());
        assertFalse(svc.toneForTest().isOn());
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        Notification after = shadowOf(nm).getNotification(Notifier.ID);
        assertNotNull(after);
        assertEquals("Play", after.actions[0].title.toString());
        assertTrue((after.flags & Notification.FLAG_ONGOING_EVENT) == 0);

        // swiping the app away clears it
        svc.onTaskRemoved(new Intent());
        assertEquals(0, shadowOf(nm).getActiveNotifications().length);
    }

    @Test
    public void minimisedShowsTheIcon() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        assertEquals(0, shadowOf(nm).getActiveNotifications().length);
        c.pause().stop();
        Notification n = shadowOf(nm).getNotification(Notifier.ID);
        assertNotNull(n);
        assertEquals("440 Hz · Sine", n.extras.getString(Notification.EXTRA_TITLE));
        assertEquals("Play", n.actions[0].title.toString());
        c.start().resume();
        assertEquals(0, shadowOf(nm).getActiveNotifications().length);
    }

    @Test
    public void aboutDialog() throws Exception {
        MainActivity a = start();
        View about = a.findViewById(R.id.about);
        assertEquals(View.VISIBLE, about.getVisibility());
        about.performClick();
        ShadowLooper.idleMainLooper();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(d);
        String body = allText(d.getWindow().getDecorView());
        assertTrue(body, body.contains("Frequency Generator"));
        assertTrue(body, body.contains("Version " + BuildConfig.VERSION_NAME));
        assertTrue(body, body.contains("github.com/solutions418"));
        renderDialog(d, "about");
    }

    @Test
    public void launcherIcon() throws Exception {
        Drawable icon = app.getDrawable(R.mipmap.ic_launcher);
        int size = 432;
        Bitmap full = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, size, size);
        icon.draw(new Canvas(full));
        assertEquals(0xFFFF9500, full.getPixel(size / 2, 10)); // orange border
        assertTrue(full.getPixel(size / 2, 60) != 0xFFFF9500);
        save(full, "icon");
    }

    private static String allText(View v) {
        StringBuilder sb = new StringBuilder();
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append('\n');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) sb.append(allText(g.getChildAt(i)));
        }
        return sb.toString();
    }

    private void render(android.app.Activity a, String name) throws Exception {
        ShadowLooper.idleMainLooper();
        View root = a.getWindow().getDecorView();
        Bitmap bmp = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(a.getColor(R.color.background));
        root.draw(c);
        save(bmp, name);
    }

    private void renderDialog(AlertDialog d, String name) throws Exception {
        View root = d.getWindow().getDecorView();
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, root.getWidth()), Math.max(1, root.getHeight()),
                Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        save(bmp, name);
    }

    private static void save(Bitmap bmp, String name) throws Exception {
        File dir = new File("build/screenshots");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
