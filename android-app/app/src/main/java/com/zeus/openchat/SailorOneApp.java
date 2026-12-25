package com.zeus.openchat;

import android.app.Application;
import android.util.Log;

import com.google.firebase.FirebaseApp;

public final class SailorOneApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        FirebaseApp app = FirebaseApp.initializeApp(this);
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
}
