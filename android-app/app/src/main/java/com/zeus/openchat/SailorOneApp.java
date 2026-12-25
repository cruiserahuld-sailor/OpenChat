package com.zeus.openchat;

import android.app.Application;
import android.util.Log;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

public final class SailorOneApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        FirebaseApp.initializeApp(this);
        if (BuildConfig.DEBUG && !FirebaseApp.getApps(this).isEmpty()) {
            try {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance());
            } catch (Exception error) {
                Log.w("SailorOne", "App Check debug provider could not be installed.", error);
            }
        }
    }
}
