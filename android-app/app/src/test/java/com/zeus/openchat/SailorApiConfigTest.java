package com.zeus.openchat;

import org.junit.Test;
import static org.junit.Assert.*;

public final class SailorApiConfigTest {
    @Test public void blankBaseUrlDisablesBackend() {
        assertEquals("", SailorApiConfig.normalizeBaseUrl(""));
        assertEquals("", SailorApiConfig.normalizeBaseUrl("   "));
    }

    @Test public void acceptsHttpsAndRemovesTrailingSlash() {
        assertEquals("https://api.example.com/api",
                SailorApiConfig.normalizeBaseUrl("https://api.example.com/api/"));
    }

    @Test public void rejectsHttpAndCredentialBearingUrls() {
        assertEquals("", SailorApiConfig.normalizeBaseUrl("http://api.example.com"));
        assertEquals("", SailorApiConfig.normalizeBaseUrl("https://user:pass@api.example.com"));
    }

    @Test public void rejectsQueryAndFragmentInBaseUrl() {
        assertEquals("", SailorApiConfig.normalizeBaseUrl("https://api.example.com/api?token=x"));
        assertEquals("", SailorApiConfig.normalizeBaseUrl("https://api.example.com/api#section"));
    }

    @Test public void rejectsMalformedAndTraversalBaseUrls() {
        assertEquals("", SailorApiConfig.normalizeBaseUrl("not a url"));
        assertEquals("", SailorApiConfig.normalizeBaseUrl("https://api.example.com/a/../b"));
    }
}
