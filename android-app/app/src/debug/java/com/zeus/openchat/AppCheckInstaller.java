package com.zeus.openchat;

import android.content.Context;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

/** Debug-only App Check provider. Its token must be registered privately in Firebase Console. */
final class AppCheckInstaller {
    private AppCheckInstaller() {}

    static void install(Context context) {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance());
    }
}
