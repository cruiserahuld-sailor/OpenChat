package com.zeus.openchat;

import android.app.Application;
import android.util.Log;

import com.google.firebase.FirebaseApp;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import java.util.concurrent.TimeUnit;

public final class SailorOneApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        FirebaseApp app = FirebaseApp.initializeApp(this);
        if (BuildConfig.SAILOR_API_BASE_URL != null && !BuildConfig.SAILOR_API_BASE_URL.trim().isEmpty()) {
            scheduleDailyJobRefresh();
        }
        scheduleFollowUpReminders();
        if (app != null) {
            try {
                // Install the build-variant-specific provider before any Firebase product is used.
                AppCheckInstaller.install(this);
            } catch (Exception error) {
                // Fail visibly in diagnostics without disabling Firebase security enforcement.
                Log.e("SailorOne", "App Check provider installation failed.", error);
            }
        }
    }

    private void scheduleFollowUpReminders() {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                FollowUpReminderWorker.class, 24, TimeUnit.HOURS, 1, TimeUnit.HOURS)
                .build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "sailor-one-local-follow-up-reminders",
                ExistingPeriodicWorkPolicy.KEEP,
                request);
    }

    private void scheduleDailyJobRefresh() {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                DailyJobRefreshWorker.class, 24, TimeUnit.HOURS, 2, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "sailor-one-daily-saved-feed-sync",
                ExistingPeriodicWorkPolicy.KEEP,
                request);
    }
}
