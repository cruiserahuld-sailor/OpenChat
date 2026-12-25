package com.zeus.openchat;

import org.junit.Test;
import static org.junit.Assert.*;

public final class SailorApiClientTest {
    @Test public void blankBaseUrlDisablesBackend() {
        assertEquals("", SailorApiClient.normalizeBaseUrl(""));
        assertEquals("", SailorApiClient.normalizeBaseUrl("   "));
    }

    @Test public void acceptsHttpsAndRemovesTrailingSlash() {
        assertEquals("https://api.example.com/api",
                SailorApiClient.normalizeBaseUrl("https://api.example.com/api/"));
    }

    @Test public void rejectsHttpAndCredentialBearingUrls() {
        assertEquals("", SailorApiClient.normalizeBaseUrl("http://api.example.com"));
        assertEquals("", SailorApiClient.normalizeBaseUrl("https://user:pass@api.example.com"));
    }

    @Test public void rejectsQueryAndFragmentInBaseUrl() {
        assertEquals("", SailorApiClient.normalizeBaseUrl("https://api.example.com/api?token=x"));
        assertEquals("", SailorApiClient.normalizeBaseUrl("https://api.example.com/api#section"));
    }

    @Test public void rejectsMalformedAndTraversalBaseUrls() {
        assertEquals("", SailorApiClient.normalizeBaseUrl("not a url"));
        assertEquals("", SailorApiClient.normalizeBaseUrl("https://api.example.com/a/../b"));
    }
}
