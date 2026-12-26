package com.zeus.openchat;

import java.net.URI;

/** Pure URL validation so the security rules can be unit-tested without Android runtime classes. */
final class SailorApiConfig {
    private SailorApiConfig() {}

    static boolean isValidHttpsUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            URI uri = URI.create(value.trim());
            return "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null
                    && !uri.getHost().trim().isEmpty()
                    && uri.getUserInfo() == null
                    && uri.getPort() != 0
                    && uri.getPort() <= 65535;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    static String normalizeBaseUrl(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        try {
            URI uri = URI.create(value.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getHost().trim().isEmpty()
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null
                    || uri.getPort() == 0
                    || uri.getPort() > 65535) {
                return "";
            }
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            String decodedPath = uri.getPath() == null ? "" : uri.getPath();
            if (decodedPath.contains("..") || decodedPath.contains("\\\\")) return "";
            while (path.endsWith("/") && !path.isEmpty()) path = path.substring(0, path.length() - 1);
            return "https://" + uri.getRawAuthority() + path;
        } catch (IllegalArgumentException error) {
            return "";
        }
    }
}
