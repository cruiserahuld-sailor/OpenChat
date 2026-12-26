package com.zeus.openchat;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Daily on-device synchronisation of already-discovered job leads and the
 * backend scan-run health record. It does not crawl public career sites.
 */
public final class DailyJobRefreshWorker extends Worker {
    public DailyJobRefreshWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        SharedPreferences prefs = getApplicationContext()
                .getSharedPreferences("sailor_one_refresh", Context.MODE_PRIVATE);
        prefs.edit().putLong("job_feed_last_attempt", System.currentTimeMillis()).apply();
        if (BuildConfig.SAILOR_API_BASE_URL == null || BuildConfig.SAILOR_API_BASE_URL.trim().isEmpty()) {
            prefs.edit().putString("job_feed_status", "backend_not_configured").apply();
            return Result.failure();
        }

        if (FirebaseApp.getApps(getApplicationContext()).isEmpty()) {
            prefs.edit().putString("job_feed_status", "firebase_not_configured").apply();
            return Result.retry();
        }

        final FirebaseUser user;
        try {
            user = FirebaseAuth.getInstance(FirebaseApp.getInstance()).getCurrentUser();
        } catch (IllegalStateException unavailable) {
            prefs.edit().putString("job_feed_status", "firebase_unavailable").apply();
            return Result.retry();
        }
        if (user == null) {
            prefs.edit().putString("job_feed_status", "firebase_sign_in_required").apply();
            return Result.retry();
        }

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<JSONObject> response = new AtomicReference<>();
        AtomicReference<String> failure = new AtomicReference<>();
        new SailorApiClient().getJobs(user, new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject value) {
                response.set(value);
                latch.countDown();
            }
            @Override public void onError(String message) {
                failure.set(message);
                latch.countDown();
            }
        });

        try {
            if (!latch.await(25, TimeUnit.SECONDS)) {
                prefs.edit().putString("job_feed_status", "sync_timeout").apply();
                return Result.retry();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Result.retry();
        }

        JSONObject payload = response.get();
        if (payload == null) {
            prefs.edit().putString("job_feed_status",
                    failure.get() == null ? "sync_failed" : failure.get()).apply();
            return Result.retry();
        }

        JSONArray leads = payload.optJSONArray("data");
        if (leads == null) leads = new JSONArray();
        Set<String> currentIds = new HashSet<>();
        for (int i = 0; i < leads.length(); i++) {
            JSONObject lead = leads.optJSONObject(i);
            if (lead == null) continue;
            String id = lead.optString("id", "");
            if (!id.isEmpty()) currentIds.add(id);
        }

        Set<String> previousIds = new HashSet<>();
        try {
            JSONArray previous = new JSONArray(prefs.getString("job_feed_ids", "[]"));
            for (int i = 0; i < previous.length(); i++) {
                String id = previous.optString(i, "");
                if (!id.isEmpty()) previousIds.add(id);
            }
        } catch (Exception ignored) {
            // A malformed cache is treated as an empty prior snapshot, never as job data.
        }
        boolean hadPriorSnapshot = prefs.contains("job_feed_ids");
        int newlyAvailable = 0;
        for (String id : currentIds) if (!previousIds.contains(id)) newlyAvailable++;

        JSONArray idSnapshot = new JSONArray();
        for (String id : currentIds) idSnapshot.put(id);
        JSONObject latestScan = payload.optJSONObject("latest_scan");
        SharedPreferences.Editor editor = prefs.edit()
                .putString("job_feed_json", payload.toString())
                .putString("job_feed_ids", idSnapshot.toString())
                .putInt("job_feed_count", leads.length())
                .putLong("job_feed_last_success", System.currentTimeMillis())
                .putString("job_feed_status", "success")
                .putInt("job_feed_new_count", newlyAvailable);
        if (latestScan != null) {
            editor.putString("job_scan_status", latestScan.optString("status", "unknown"));
            editor.putString("job_scan_started_at", latestScan.optString("started_at", ""));
            editor.putString("job_scan_finished_at", latestScan.optString("finished_at", ""));
            editor.putInt("job_scan_sources_checked", latestScan.optInt("sources_checked", 0));
            editor.putInt("job_scan_new_jobs", latestScan.optInt("new_jobs", 0));
            editor.putString("job_scan_summary", latestScan.optString("summary", ""));
            editor.putString("job_scan_error", latestScan.optString("error_message", ""));
        }
        editor.apply();
        if (hadPriorSnapshot && newlyAvailable > 0) {
            notifyNewRoles(getApplicationContext(), newlyAvailable);
        }
        return Result.success();
    }

    private void notifyNewRoles(Context context, int count) {
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        String channelId = "sailor_one_job_digest";
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(
                    channelId, "New shipboard job leads", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent launch = new Intent(context, MainActivity.class);
        launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(context, 7002, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, channelId)
                : new Notification.Builder(context);
        manager.notify(7002, builder.setSmallIcon(R.drawable.ic_sailor_one)
                .setContentTitle("New shipboard roles found")
                .setContentText(count + " new listings from your saved official sources. Review them in Sailor One.")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build());
    }
}
