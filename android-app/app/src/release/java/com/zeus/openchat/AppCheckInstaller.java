package com.zeus.openchat;

import android.content.Context;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/** Production attestation provider. Never falls back to the debug provider. */
final class AppCheckInstaller {
    private AppCheckInstaller() {}

    static void install(Context context) {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance());
    }
}
