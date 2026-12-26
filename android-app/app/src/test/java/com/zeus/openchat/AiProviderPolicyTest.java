package com.zeus.openchat;

import org.junit.Test;

import static org.junit.Assert.*;

public final class AiProviderPolicyTest {
    @Test public void backendIsSelectedWhenGeminiIsUnavailableAndOwnerBackendIsReady() {
        assertTrue(AiProviderPolicy.shouldUseBackendWhenGeminiUnavailable(true, true, true));
    }

    @Test public void backendIsNotSelectedWhenGeminiIsAvailable() {
        assertFalse(AiProviderPolicy.shouldUseBackendWhenGeminiUnavailable(false, true, true));
    }

    @Test public void backendIsNotSelectedWithoutConfiguredEndpoint() {
        assertFalse(AiProviderPolicy.shouldUseBackendWhenGeminiUnavailable(true, false, true));
    }

    @Test public void backendIsNotSelectedWithoutAuthenticatedOwner() {
        assertFalse(AiProviderPolicy.shouldUseBackendWhenGeminiUnavailable(true, true, false));
    }

    @Test public void backendIsNotSelectedWhenNoProviderCanRun() {
        assertFalse(AiProviderPolicy.shouldUseBackendWhenGeminiUnavailable(true, false, false));
    }
}
