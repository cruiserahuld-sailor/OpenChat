package com.zeus.openchat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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
            if (!isAllowedStatus(event.toStatus) || event.changedAt <= 0L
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

        StatusEvent(String opportunityId, String fromStatus, String toStatus, long changedAt) {
            this.opportunityId = opportunityId;
            this.fromStatus = fromStatus;
            this.toStatus = toStatus;
            this.changedAt = changedAt;
        }
    }

    static List<StatusEvent> eventsForOpportunity(String backupId, List<StatusEvent> events) {
        if (events == null || events.isEmpty()) return Collections.emptyList();
        List<StatusEvent> matching = new ArrayList<>();
        for (StatusEvent event : events) {
            if (event != null && backupId != null && backupId.equals(event.opportunityId)) {
                matching.add(event);
            }
        }
        return matching;
    }
}
