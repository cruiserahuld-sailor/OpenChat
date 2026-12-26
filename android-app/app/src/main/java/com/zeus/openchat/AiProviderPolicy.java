package com.zeus.openchat;

/** Keeps provider selection fail-closed when Gemini is unavailable. */
final class AiProviderPolicy {
    private AiProviderPolicy() {}

    static boolean shouldUseBackendWhenGeminiUnavailable(
            boolean geminiUnavailable,
            boolean backendConfigured,
            boolean ownerAuthenticated) {
        return geminiUnavailable && backendConfigured && ownerAuthenticated;
    }
}
