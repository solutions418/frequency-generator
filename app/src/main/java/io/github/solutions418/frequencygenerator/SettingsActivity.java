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

import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/**
 * Slider range (anywhere in 1 to 22,000 Hz), logarithmic or linear slider,
 * and the +/- step. Each change is saved as soon as it's valid.
 */
public class SettingsActivity extends Activity {

    private static final double[] STEP_PRESETS = {0.1, 1, 10, 100, 1000};

    private Prefs prefs;
    private EditText minEdit, maxEdit, stepEdit;
    private TextView rangeError, stepError;
    private Button logButton, linearButton;
    private boolean filling;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        prefs = new Prefs(this);

        View root = findViewById(R.id.root);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                        | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setFitsSystemWindows(true);
        }

        minEdit = findViewById(R.id.min_edit);
        maxEdit = findViewById(R.id.max_edit);
        stepEdit = findViewById(R.id.step_edit);
        rangeError = findViewById(R.id.range_error);
        stepError = findViewById(R.id.step_error);
        logButton = findViewById(R.id.scale_log);
        linearButton = findViewById(R.id.scale_linear);

        findViewById(R.id.back).setOnClickListener(v -> finish());
        logButton.setOnClickListener(v -> setLog(true));
        linearButton.setOnClickListener(v -> setLog(false));
        findViewById(R.id.reset).setOnClickListener(v -> {
            prefs.resetSettings();
            fill();
        });

        ViewGroup presets = findViewById(R.id.step_presets);
        for (int i = 0; i < presets.getChildCount() && i < STEP_PRESETS.length; i++) {
            double s = STEP_PRESETS[i];
            Button b = (Button) presets.getChildAt(i);
            b.setText(FreqScale.format(s));
            b.setOnClickListener(v -> stepEdit.setText(FreqScale.format(s)));
        }

        TextWatcher rangeWatcher = new Watcher(this::checkRange);
        minEdit.addTextChangedListener(rangeWatcher);
        maxEdit.addTextChangedListener(rangeWatcher);
        stepEdit.addTextChangedListener(new Watcher(this::checkStep));
        fill();
    }

    private void fill() {
        filling = true;
        minEdit.setText(FreqScale.format(prefs.min()).replace(",", ""));
        maxEdit.setText(FreqScale.format(prefs.max()).replace(",", ""));
        stepEdit.setText(FreqScale.format(prefs.step()).replace(",", ""));
        filling = false;
        rangeError.setVisibility(View.GONE);
        stepError.setVisibility(View.GONE);
        updateScale();
    }

    private void setLog(boolean log) {
        prefs.setLogScale(log);
        updateScale();
    }

    private void updateScale() {
        boolean log = prefs.logScale();
        logButton.setSelected(log);
        linearButton.setSelected(!log);
    }

    private void checkRange() {
        if (filling) return;
        double min = FreqScale.parse(minEdit.getText().toString());
        double max = FreqScale.parse(maxEdit.getText().toString());
        String err = FreqScale.checkRange(min, max);
        if (err != null) {
            rangeError.setText(err);
            rangeError.setVisibility(View.VISIBLE);
            return;
        }
        rangeError.setVisibility(View.GONE);
        prefs.setRange(min, max);
    }

    private void checkStep() {
        if (filling) return;
        double s = FreqScale.parse(stepEdit.getText().toString());
        if (Double.isNaN(s) || s < FreqScale.MIN_STEP || s > FreqScale.MAX_STEP) {
            stepError.setText(R.string.step_error);
            stepError.setVisibility(View.VISIBLE);
            return;
        }
        stepError.setVisibility(View.GONE);
        prefs.setStep(Math.round(s * 100) / 100.0);
    }

    private static final class Watcher implements TextWatcher {
        private final Runnable r;

        Watcher(Runnable r) {
            this.r = r;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            r.run();
        }
    }
}
