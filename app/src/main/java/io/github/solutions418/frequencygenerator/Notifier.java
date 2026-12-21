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
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;

/** The status-bar icon and its notification, with Play or Stop on it. */
final class Notifier {

    static final String CHANNEL = "tone";
    static final int ID = 1;

    private Notifier() {
    }

    static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL,
                c.getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW);
        ch.setDescription(c.getString(R.string.channel_description));
        ch.setShowBadge(false);
        ch.setSound(null, null);
        nm.createNotificationChannel(ch);
    }

    static String waveName(Context c, int wave) {
        String[] names = c.getResources().getStringArray(R.array.wave_names);
        return names[Math.max(0, Math.min(names.length - 1, wave))];
    }

    static Notification build(Context c, boolean playing, double freq, int wave) {
        ensureChannel(c);
        Intent open = new Intent(c, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent content = PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Action action;
        if (playing) {
            PendingIntent stop = PendingIntent.getService(c, 2,
                    new Intent(c, ToneService.class).setAction(ToneService.ACTION_STOP),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            action = new Notification.Action.Builder(
                    Icon.createWithResource(c, R.drawable.ic_stop), c.getString(R.string.stop), stop).build();
        } else {
            PendingIntent play = PendingIntent.getForegroundService(c, 1,
                    new Intent(c, ToneService.class).setAction(ToneService.ACTION_PLAY),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            action = new Notification.Action.Builder(
                    Icon.createWithResource(c, R.drawable.ic_play), c.getString(R.string.play), play).build();
        }

        String title = FreqScale.format(freq) + " Hz · " + waveName(c, wave);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_wave)
                .setContentTitle(title)
                .setContentText(c.getString(playing ? R.string.notif_playing : R.string.notif_stopped))
                .setContentIntent(content)
                .addAction(action)
                .setOngoing(playing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(c.getColor(R.color.accent));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // show it at once instead of after Android's usual 10-second wait
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    /** The icon while the app is in the background and not playing: tap Play to start again. */
    static void showStopped(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        Prefs p = new Prefs(c);
        try {
            nm.notify(ID, build(c, false, p.frequency(), p.wave()));
        } catch (SecurityException ignored) {
            // notifications not allowed
        }
    }

    static void cancel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID);
    }
}
