package com.zeus.openchat;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/** Pure validation for the status-history portion of local JSON backups. */
final class BackupStatusValidator {
    private static final List<String> ALLOWED = Collections.unmodifiableList(Arrays.asList(
            "Interested", "Researching", "Registered", "Enquiry", "Applied", "Assessment",
            "Interview", "Offer", "Joining", "Hired", "Rejected", "Withdrawn"));

    private BackupStatusValidator() { }

    static boolean isAllowedStatus(String value) {
        return value != null && ALLOWED.contains(value);
    }

    /**
     * Compare source URLs conservatively. Canonicalises scheme/host casing, default
     * ports, dot segments and fragments, and removes known analytics parameters.
     * It deliberately preserves the path, meaningful query parameters and their
     * order because these can identify distinct requisitions on the same portal.
     */
    static boolean sameOpportunitySource(String left, String right) {
        return normalizeOpportunitySource(left).equals(normalizeOpportunitySource(right));
    }

    static String normalizeOpportunitySource(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        String raw = value.trim();
        try {
            URI uri = new URI(raw).normalize();
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || uri.isOpaque()) return raw;
            scheme = scheme.toLowerCase(Locale.ROOT);
            host = host.toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            if ((scheme.equals("http") && port == 80)
                    || (scheme.equals("https") && port == 443)) port = -1;

            String query = withoutTrackingParameters(uri.getRawQuery());
            // Compose from raw URI components so existing percent-escapes are not
            // double-encoded by the multi-argument URI constructor.
            StringBuilder canonical = new StringBuilder(scheme).append("://");
            if (uri.getRawUserInfo() != null) canonical.append(uri.getRawUserInfo()).append('@');
            if (host.indexOf(':') >= 0 && !host.startsWith("[")) {
                canonical.append('[').append(host).append(']');
            } else {
                canonical.append(host);
            }
            if (port >= 0) canonical.append(':').append(port);
            if (uri.getRawPath() != null) canonical.append(uri.getRawPath());
            if (query != null) canonical.append('?').append(query);
            return canonical.toString();
        } catch (URISyntaxException | IllegalArgumentException ex) {
            // Invalid or non-HTTP source values are compared exactly after trimming;
            // never guess that two malformed references identify the same vacancy.
            return raw;
        }
    }

    private static String withoutTrackingParameters(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) return rawQuery;
        List<String> kept = new ArrayList<>();
        for (String part : rawQuery.split("&", -1)) {
            String rawName = part.contains("=") ? part.substring(0, part.indexOf('=')) : part;
            String name;
            try {
                name = URLDecoder.decode(rawName, StandardCharsets.UTF_8.name()).toLowerCase(Locale.ROOT);
            } catch (Exception ex) {
                kept.add(part);
                continue;
            }
            if (name.startsWith("utm_") || name.equals("gclid") || name.equals("dclid")
                    || name.equals("fbclid") || name.equals("msclkid") || name.equals("mc_cid")
                    || name.equals("mc_eid") || name.equals("_ga") || name.equals("_gl")
                    || name.equals("mkt_tok") || name.equals("_hsenc") || name.equals("_hsmi")) {
                continue;
            }
            kept.add(part);
        }
        return kept.isEmpty() ? null : String.join("&", kept);
    }

    /** Return array indices in oldest-first order for safe re-insertion into an auto-ID history table. */
    static List<Integer> oldestFirstIndices(int count) {
        List<Integer> indices = new ArrayList<>();
        for (int i = count - 1; i >= 0; i--) indices.add(i);
        return indices;
    }

    /**
     * Export order is newest-first. Validate the transition chain in chronological
     * order and reject timestamps that move backwards. Equal timestamps are valid:
     * the database uses its row ID as a stable tie-breaker for same-millisecond edits.
     */
    static boolean hasValidStatusChain(String backupId, String expectedCurrent,
                                       List<StatusEvent> newestFirst) {
        if (backupId == null || backupId.trim().isEmpty()
                || !isAllowedStatus(expectedCurrent) || newestFirst == null || newestFirst.isEmpty()) {
            return false;
        }

        String previousTo = null;
        long previousChangedAt = 0L;
        int matched = 0;
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            StatusEvent event = newestFirst.get(i);
            if (event == null || !backupId.equals(event.opportunityId)) continue;
            if (!event.fromStatusPresent || !isAllowedStatus(event.toStatus)
                    || (event.fromStatus != null && !isAllowedStatus(event.fromStatus))
                    || event.changedAt <= 0L
                    || (matched > 0 && event.changedAt < previousChangedAt)) {
                return false;
            }
            if (matched == 0) {
                if (event.fromStatus != null) return false;
            } else if (event.fromStatus == null || !previousTo.equals(event.fromStatus)) {
                return false;
            }
            previousTo = event.toStatus;
            previousChangedAt = event.changedAt;
            matched++;
        }
        return matched > 0 && expectedCurrent.equals(previousTo);
    }

    static final class StatusEvent {
        final String opportunityId;
        final String fromStatus;
        final String toStatus;
        final long changedAt;
        final boolean fromStatusPresent;

        StatusEvent(String opportunityId, String fromStatus, String toStatus, long changedAt) {
            this(opportunityId, fromStatus, toStatus, changedAt, true);
        }

        StatusEvent(String opportunityId, String fromStatus, String toStatus,
                    long changedAt, boolean fromStatusPresent) {
            this.opportunityId = opportunityId;
            this.fromStatus = fromStatus;
            this.toStatus = toStatus;
            this.changedAt = changedAt;
            this.fromStatusPresent = fromStatusPresent;
        }
    }
}
