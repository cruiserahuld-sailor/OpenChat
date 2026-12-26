package com.zeus.openchat;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Local-only follow-up reminders. Reads the existing encrypted-device-bound
 * application database; never contacts the network or uploads opportunity data.
 */
public final class FollowUpReminderWorker extends Worker {
    private static final String CHANNEL_ID = "sailor_one_follow_ups";
    private static final String PREFS = "sailor_one_follow_up_notifications";

    public FollowUpReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull @Override public Result doWork() {
        Context context = getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return Result.success();
        }

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return Result.retry();
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "Application follow-ups", NotificationManager.IMPORTANCE_DEFAULT));
        }

        long now = System.currentTimeMillis();
        long horizon = now + 24L * 60L * 60L * 1000L;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            db = SQLiteDatabase.openDatabase(
                    context.getDatabasePath("sailor_one_local.db").getAbsolutePath(),
                    null, SQLiteDatabase.OPEN_READONLY);
            cursor = db.rawQuery(
                    "SELECT id, company, role, follow_up_at FROM opportunities " +
                    "WHERE follow_up_at IS NOT NULL AND follow_up_at <= ? " +
                    "ORDER BY follow_up_at ASC LIMIT 20",
                    new String[]{String.valueOf(horizon)});
            SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
            while (cursor.moveToNext()) {
                long id = cursor.getLong(0);
                String company = cursor.getString(1);
                String role = cursor.getString(2);
                long dueAt = cursor.getLong(3);
                String dedupeKey = "sent_" + id;
                String dueMarker = String.valueOf(dueAt);
                if (dueMarker.equals(prefs.getString(dedupeKey, ""))) continue;

                int notificationId = (int) (id ^ (id >>> 32));
                Intent launch = new Intent(context, MainActivity.class);
                launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent pendingIntent = PendingIntent.getActivity(
                        context, notificationId, launch,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                String title = dueAt < now ? "Follow-up is overdue" : "Follow-up due soon";
                String body = company + " · " + role + " — " + dateFormat.format(new Date(dueAt));
                Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(context, CHANNEL_ID)
                        : new Notification.Builder(context);
                Notification notification = builder
                        .setSmallIcon(R.drawable.ic_sailor_one)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(new Notification.BigTextStyle().bigText(body))
                        .setContentIntent(pendingIntent)
                        .setAutoCancel(true)
                        .build();
                manager.notify(notificationId, notification);
                prefs.edit().putString(dedupeKey, dueMarker).apply();
            }
            return Result.success();
        } catch (Exception error) {
            return Result.retry();
        } finally {
            if (cursor != null) cursor.close();
            if (db != null) db.close();
        }
    }
}
