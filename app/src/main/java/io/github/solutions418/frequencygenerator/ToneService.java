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

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

/**
 * Plays the tone. It runs as a foreground service while playing, so the tone
 * keeps going with the app in the background, with an icon in the status bar
 * and Stop in its notification.
 */
public class ToneService extends Service {

    static final String ACTION_PLAY = "io.github.solutions418.frequencygenerator.PLAY";
    static final String ACTION_STOP = "io.github.solutions418.frequencygenerator.STOP";
    private static final String TAG = "ToneService";

    /** Set by MainActivity while it is on screen. */
    static volatile boolean uiVisible;

    interface Listener {
        void onPlayingChanged(boolean playing);
    }

    class LocalBinder extends Binder {
        ToneService service() {
            return ToneService.this;
        }
    }

    private final IBinder binder = new LocalBinder();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();

    private Tone tone;
    private Prefs prefs;
    private Listener listener;
    private boolean playing;
    private boolean audioRunning; // guarded by lock
    private boolean noisyRegistered;

    private final Runnable refreshNotification = this::postNotification;

    /** Headphones unplugged: stop rather than blast the tone out of the speaker. */
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) stop();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
        tone = new Tone(sampleRate());
        loadPrefs();
        Notifier.ensureChannel(this);
    }

    private int sampleRate() {
        int r = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
        // 22 kHz needs at least 44.1 kHz
        return r >= 44100 && r <= 192000 ? r : 48000;
    }

    private void loadPrefs() {
        tone.setFrequency(prefs.frequency());
        tone.setWave(prefs.wave());
        tone.setVolume(prefs.volume() / 100.0);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_PLAY.equals(action)) {
            play();
        } else if (ACTION_STOP.equals(action)) {
            stop();
        }
        if (!playing && !audioRunningNow()) stopSelfIfIdle();
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // the app was swiped away: stop and take the icon away
        stopNow();
        Notifier.cancel(this);
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        stopNow();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ------------------------------------------------------------ controls

    void setListener(Listener l) {
        listener = l;
    }

    boolean isPlaying() {
        return playing;
    }

    void setFrequency(double hz) {
        tone.setFrequency(hz);
        scheduleNotificationRefresh();
    }

    void setWave(int wave) {
        tone.setWave(wave);
        scheduleNotificationRefresh();
    }

    void setVolume(int percent) {
        tone.setVolume(percent / 100.0);
    }

    double frequency() {
        return tone.getFrequency();
    }

    void play() {
        loadPrefs(); // the app saves everything before asking to play
        if (!playing) {
            Notification n = Notifier.build(this, true, tone.getFrequency(), tone.getWave());
            try {
                startForeground(Notifier.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } catch (RuntimeException e) {
                // Android refuses a foreground start from the background; nothing to do
                Log.w(TAG, "can't start in the foreground", e);
                notifyListener();
                stopSelfIfIdle();
                return;
            }
            playing = true;
            registerNoisy();
        }
        synchronized (lock) {
            tone.start();
            if (!audioRunning) {
                audioRunning = true;
                Thread t = new Thread(this::audioLoop, "tone");
                t.setPriority(Thread.MAX_PRIORITY);
                t.start();
            }
        }
        notifyListener();
    }

    void stop() {
        if (!playing) return;
        playing = false;
        tone.stop(); // the audio thread fades out, then ends
        unregisterNoisy();
        main.removeCallbacks(refreshNotification);
        if (uiVisible) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            // in the background: leave the icon, now with Play on it
            stopForeground(STOP_FOREGROUND_DETACH);
            postNotification();
        }
        notifyListener();
    }

    /** Stop without waiting for the fade (the service is going away). */
    private void stopNow() {
        if (playing) {
            playing = false;
            unregisterNoisy();
            stopForeground(STOP_FOREGROUND_REMOVE);
        }
        tone.stop();
        notifyListener();
    }

    private void notifyListener() {
        if (listener != null) listener.onPlayingChanged(playing);
    }

    private void registerNoisy() {
        if (noisyRegistered) return;
        IntentFilter f = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(noisy, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(noisy, f);
        }
        noisyRegistered = true;
    }

    private void unregisterNoisy() {
        if (!noisyRegistered) return;
        try {
            unregisterReceiver(noisy);
        } catch (IllegalArgumentException ignored) {
        }
        noisyRegistered = false;
    }

    // ------------------------------------------------------------ notification

    /** Frequency changes come thick and fast from the slider; Android drops notifications sent too often. */
    private void scheduleNotificationRefresh() {
        if (!playing && uiVisible) return;
        main.removeCallbacks(refreshNotification);
        main.postDelayed(refreshNotification, 300);
    }

    private void postNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (!playing && uiVisible) return;
        try {
            nm.notify(Notifier.ID, Notifier.build(this, playing, tone.getFrequency(), tone.getWave()));
        } catch (SecurityException ignored) {
        }
    }

    // ------------------------------------------------------------ audio

    private boolean audioRunningNow() {
        synchronized (lock) {
            return audioRunning;
        }
    }

    private void stopSelfIfIdle() {
        // stays alive while the app is bound to it
        main.post(() -> {
            if (!playing && !audioRunningNow()) stopSelf();
        });
    }

    private void audioLoop() {
        int rate = tone.sampleRate;
        int minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT);
        int chunk = rate / 200; // 5 ms
        int bufBytes = Math.max(minBuf, chunk * 4 * 4);
        AudioTrack track = null;
        boolean failed = false;
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(bufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build();
            track.play();
            float[] buf = new float[chunk];
            int quiet = 0;
            while (true) {
                tone.render(buf, chunk);
                int w = track.write(buf, 0, chunk, AudioTrack.WRITE_BLOCKING);
                if (w < 0) {
                    Log.w(TAG, "write failed: " + w);
                    failed = true;
                    break;
                }
                synchronized (lock) {
                    if (tone.isSilent()) {
                        // a few buffers of silence after the fade, then finish
                        if (++quiet > 8) {
                            audioRunning = false;
                            break;
                        }
                    } else {
                        quiet = 0;
                    }
                }
            }
            track.stop();
        } catch (RuntimeException e) {
            Log.w(TAG, "audio failed", e);
            failed = true;
        } finally {
            if (track != null) track.release();
            synchronized (lock) {
                audioRunning = false;
            }
            boolean broken = failed;
            main.post(() -> {
                if (broken) stop(); // no sound came out: show it as stopped
                if (!playing) stopSelfIfIdle();
            });
        }
    }

    // ------------------------------------------------------------ tests

    Tone toneForTest() {
        return tone;
    }
}
