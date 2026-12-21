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

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.Html;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity implements ToneService.Listener {

    private static final int REQ_NOTIFICATIONS = 1;

    private Prefs prefs;
    private ToneService service;
    private boolean bound;

    private WaveView waveView;
    private TextView freqText, waveLabel, minLabel, maxLabel, scaleLabel, volumeText;
    private SeekBar slider, volumeBar;
    private final Button[] waveButtons = new Button[Tone.WAVE_COUNT];
    private Button playButton, stopButton;
    private View minus, plus;

    private double freq, min, max, step;
    private boolean log;
    private int wave, volume;
    private boolean playing;
    private boolean movingSlider;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int repeatDir, repeats;
    private final Runnable repeat = new Runnable() {
        @Override
        public void run() {
            nudge(repeatDir);
            repeats++;
            handler.postDelayed(this, repeats < 20 ? 90 : 40);
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder b) {
            if (!(b instanceof ToneService.LocalBinder)) return;
            service = ((ToneService.LocalBinder) b).service();
            service.setListener(MainActivity.this);
            service.setFrequency(freq);
            service.setWave(wave);
            service.setVolume(volume);
            setPlaying(service.isPlaying());
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            setPlaying(false);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = new Prefs(this);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        View root = findViewById(R.id.root);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setFitsSystemWindows(true);
        }

        waveView = findViewById(R.id.wave_view);
        freqText = findViewById(R.id.frequency);
        waveLabel = findViewById(R.id.wave_label);
        minLabel = findViewById(R.id.min_label);
        maxLabel = findViewById(R.id.max_label);
        scaleLabel = findViewById(R.id.scale_label);
        volumeText = findViewById(R.id.volume_text);
        slider = findViewById(R.id.slider);
        volumeBar = findViewById(R.id.volume);
        playButton = findViewById(R.id.play);
        stopButton = findViewById(R.id.stop);
        minus = findViewById(R.id.minus);
        plus = findViewById(R.id.plus);
        waveButtons[Tone.SINE] = findViewById(R.id.wave_sine);
        waveButtons[Tone.SQUARE] = findViewById(R.id.wave_square);
        waveButtons[Tone.TRIANGLE] = findViewById(R.id.wave_triangle);
        waveButtons[Tone.SAWTOOTH] = findViewById(R.id.wave_saw);

        findViewById(R.id.about).setOnClickListener(v -> showAbout());
        findViewById(R.id.settings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.frequency_box).setOnClickListener(v -> showTypeFrequency());
        for (int i = 0; i < waveButtons.length; i++) {
            int w = i;
            waveButtons[i].setOnClickListener(v -> setWave(w));
        }
        playButton.setOnClickListener(v -> play());
        stopButton.setOnClickListener(v -> stop());
        setupStepButton(minus, -1);
        setupStepButton(plus, 1);

        slider.setMax(FreqScale.SLIDER_MAX);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int pos, boolean fromUser) {
                if (!fromUser || movingSlider) return;
                setFrequency(FreqScale.roundForSlider(FreqScale.toFreq(pos, min, max, log)), false);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        volumeBar.setMax(100);
        volumeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                if (fromUser) setVolume(v);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });

        wave = prefs.wave();
        volume = prefs.volume();
        loadSettings();
        volumeBar.setProgress(volume);
        updateVolume();
        updateWave();
        updatePlayButtons();

        bindService(new Intent(this, ToneService.class), connection, BIND_AUTO_CREATE);
        bound = true;
    }

    @Override
    protected void onStart() {
        super.onStart();
        ToneService.uiVisible = true;
        loadSettings(); // back from Settings
        if (service != null) setPlaying(service.isPlaying());
        if (!playing) Notifier.cancel(this);
    }

    @Override
    protected void onStop() {
        super.onStop();
        ToneService.uiVisible = false;
        handler.removeCallbacks(repeat);
        // minimised: leave an icon in the status bar (while playing the service already shows one)
        if (!isChangingConfigurations() && !playing) Notifier.showStopped(this);
    }

    @Override
    protected void onDestroy() {
        if (bound) {
            if (service != null) service.setListener(null);
            unbindService(connection);
            bound = false;
        }
        if (isFinishing() && !playing) Notifier.cancel(this);
        super.onDestroy();
    }

    // ------------------------------------------------------------ state

    /** Slider range, scale and step from Settings; the frequency is pulled inside a narrowed range. */
    private void loadSettings() {
        min = prefs.min();
        max = prefs.max();
        log = prefs.logScale();
        step = prefs.step();
        minLabel.setText(FreqScale.label(min));
        maxLabel.setText(FreqScale.label(max));
        scaleLabel.setText(getString(log ? R.string.scale_log_step : R.string.scale_linear_step,
                FreqScale.format(step)));
        String stepText = FreqScale.format(step) + " Hz";
        minus.setContentDescription(getString(R.string.minus_description, stepText));
        plus.setContentDescription(getString(R.string.plus_description, stepText));
        setFrequency(prefs.frequency(), true);
    }

    private void setFrequency(double f, boolean moveSlider) {
        freq = FreqScale.clamp(f, min, max);
        prefs.setFrequency(freq);
        String s = FreqScale.format(freq);
        freqText.setText(s);
        findViewById(R.id.frequency_box).setContentDescription(getString(R.string.frequency_description, s));
        waveView.setFrequency(freq);
        if (service != null) service.setFrequency(freq);
        if (moveSlider) {
            movingSlider = true;
            slider.setProgress(FreqScale.toPos(freq, min, max, log));
            movingSlider = false;
        }
        minus.setEnabled(freq > min);
        plus.setEnabled(freq < max);
    }

    private void nudge(int dir) {
        double f = FreqScale.step(freq, step, dir, min, max);
        if (f == freq) {
            handler.removeCallbacks(repeat);
            return;
        }
        setFrequency(f, true);
    }

    /** Tap for one step; hold to keep stepping (faster after a moment). */
    private void setupStepButton(View b, int dir) {
        b.setOnClickListener(v -> nudge(dir));
        b.setOnLongClickListener(v -> {
            repeatDir = dir;
            repeats = 0;
            handler.removeCallbacks(repeat);
            handler.post(repeat);
            return true;
        });
        b.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) handler.removeCallbacks(repeat);
            return false;
        });
    }

    private void setWave(int w) {
        wave = w;
        prefs.setWave(w);
        if (service != null) service.setWave(w);
        updateWave();
    }

    private void updateWave() {
        for (int i = 0; i < waveButtons.length; i++) waveButtons[i].setSelected(i == wave);
        waveView.setWave(wave);
        waveLabel.setText(getString(R.string.wave_label, Notifier.waveName(this, wave)));
    }

    private void setVolume(int v) {
        volume = v;
        prefs.setVolume(v);
        if (service != null) service.setVolume(v);
        updateVolume();
    }

    private void updateVolume() {
        volumeText.setText(String.format(Locale.getDefault(), "%d%%", volume));
        waveView.setVolume(volume);
    }

    // ------------------------------------------------------------ play / stop

    private void play() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !prefs.askedNotifications()
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            // for the icon and Stop button in the notification; it plays either way
            prefs.setAskedNotifications();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
        prefs.setFrequency(freq);
        startForegroundService(new Intent(this, ToneService.class).setAction(ToneService.ACTION_PLAY));
        setPlaying(true);
    }

    private void stop() {
        if (service != null) service.stop();
        else startService(new Intent(this, ToneService.class).setAction(ToneService.ACTION_STOP));
        setPlaying(false);
    }

    @Override
    public void onPlayingChanged(boolean p) {
        setPlaying(p);
    }

    private void setPlaying(boolean p) {
        playing = p;
        updatePlayButtons();
        waveView.setPlaying(p);
        // keep the screen on while a tone is playing with the app open
        if (p) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void updatePlayButtons() {
        playButton.setEnabled(!playing);
        stopButton.setEnabled(playing);
        playButton.setText(playing ? R.string.playing : R.string.play);
    }

    // ------------------------------------------------------------ dialogs

    private void showTypeFrequency() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setSingleLine(true);
        input.setText(FreqScale.format(freq).replace(",", ""));
        input.selectAll();
        input.setTextColor(getColor(R.color.text_primary));
        input.setHint(R.string.type_hint);
        FrameLayout box = new FrameLayout(this);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 3, pad, 0);
        box.addView(input);
        AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.type_title)
                .setMessage(getString(R.string.type_message, FreqScale.format(min), FreqScale.format(max)))
                .setView(box)
                .setPositiveButton(R.string.set, (x, y) -> applyTyped(input.getText().toString()))
                .setNegativeButton(R.string.cancel, null)
                .create();
        input.setOnEditorActionListener((v, id, e) -> {
            if (id == EditorInfo.IME_ACTION_DONE) {
                applyTyped(input.getText().toString());
                d.dismiss();
                return true;
            }
            return false;
        });
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        input.requestFocus();
    }

    void applyTyped(String text) {
        double f = FreqScale.parse(text);
        if (Double.isNaN(f)) return;
        f = Math.round(f * 100) / 100.0;
        if (f < min || f > max) {
            Toast.makeText(this, getString(R.string.typed_clamped, FreqScale.format(min), FreqScale.format(max)),
                    Toast.LENGTH_LONG).show();
        }
        setFrequency(f, true);
    }

    private void showAbout() {
        TextView tv = new TextView(this);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad / 2, pad, 0);
        tv.setTextSize(15);
        tv.setTextColor(getColor(R.color.text_primary));
        tv.setLinkTextColor(getColor(R.color.accent));
        tv.setText(Html.fromHtml(getString(R.string.about_html, BuildConfig.VERSION_NAME),
                Html.FROM_HTML_MODE_LEGACY));
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.app_name)
                .setIcon(R.mipmap.ic_launcher)
                .setView(tv)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    // ------------------------------------------------------------ tests

    double frequencyForTest() {
        return freq;
    }

    void setPlayingForTest(boolean p) {
        setPlaying(p);
        waveView.settle();
    }
}
