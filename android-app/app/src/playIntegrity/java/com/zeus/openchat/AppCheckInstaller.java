package com.zeus.openchat;

import android.content.Context;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/**
 * Play Integrity provider for the sideload-only App Check diagnostic build.
 * This variant is signed with the persistent CI debug key; do not ship as production.
 */
final class AppCheckInstaller {
    private AppCheckInstaller() {}

    static void install(Context context) {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance());
    }
}
