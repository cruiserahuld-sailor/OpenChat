package com.zeus.openchat;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public final class BackupStatusValidatorTest {
    @Test public void importsNewestFirstExportInOldestFirstInsertionOrder() {
        assertEquals(Arrays.asList(3, 2, 1, 0), BackupStatusValidator.oldestFirstIndices(4));
        assertTrue(BackupStatusValidator.oldestFirstIndices(0).isEmpty());
    }

    @Test public void acceptsValidNewestFirstTransitionChain() {
        assertTrue(BackupStatusValidator.hasValidStatusChain("7", "Interview", Arrays.asList(
                event("7", "Applied", "Interview", 300L),
                event("7", "Interested", "Applied", 200L),
                event("7", null, "Interested", 100L))));
    }

    @Test public void acceptsEqualTimestampsBecauseDatabaseUsesStableRowIdTieBreak() {
        assertTrue(BackupStatusValidator.hasValidStatusChain("7", "Applied", Arrays.asList(
                event("7", "Interested", "Applied", 100L),
                event("7", null, "Interested", 100L))));
    }

    @Test public void rejectsChronologicallyReversedTimestamps() {
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Interview", Arrays.asList(
                event("7", "Applied", "Interview", 100L),
                event("7", null, "Applied", 200L))));
    }

    @Test public void rejectsMissingFromStatusFieldButAcceptsExplicitNullBaseline() {
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Applied", Arrays.asList(
                new BackupStatusValidator.StatusEvent("7", null, "Applied", 100L, false))));
        assertTrue(BackupStatusValidator.hasValidStatusChain("7", "Applied", Arrays.asList(
                new BackupStatusValidator.StatusEvent("7", null, "Applied", 100L, true))));
    }

    @Test public void rejectsMissingBaseline() {
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Applied", Collections.singletonList(
                event("7", "Interested", "Applied", 200L))));
    }

    @Test public void rejectsBrokenTransition() {
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Interview", Arrays.asList(
                event("7", "Rejected", "Interview", 300L),
                event("7", null, "Applied", 100L))));
    }

    @Test public void rejectsCurrentStageMismatch() {
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Offer", Arrays.asList(
                event("7", null, "Applied", 100L))));
    }

    @Test public void rejectsInvalidFromStatusEvenWhenTransitionLinks() {
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Applied", Arrays.asList(
                event("7", "Unknown", "Applied", 200L),
                event("7", null, "Interested", 100L))));
    }

    @Test public void rejectsEmptyHistory() {
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Applied", Collections.emptyList()));
    }

    @Test public void rejectsInvalidStageAndNonPositiveTimestamp() {
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Unknown", Arrays.asList(
                event("7", null, "Unknown", 100L))));
        assertFalse(BackupStatusValidator.hasValidStatusChain("7", "Applied", Arrays.asList(
                event("7", null, "Applied", 0L))));
    }

    @Test public void ignoresEventsBelongingToOtherApplications() {
        assertTrue(BackupStatusValidator.hasValidStatusChain("7", "Applied", Arrays.asList(
                event("8", null, "Interview", 500L),
                event("7", null, "Applied", 100L))));
    }

    @Test public void normalizesHostCaseDefaultPortFragmentsAndTrackingParameters() {
        assertTrue(BackupStatusValidator.sameOpportunitySource(
                " HTTPS://JOBS.EXAMPLE:443/roles/123?utm_source=newsletter&id=123#details ",
                "https://jobs.example/roles/123?id=123"));
    }

    @Test public void preservesDistinctRequisitionPathsAndMeaningfulQueryParameters() {
        assertFalse(BackupStatusValidator.sameOpportunitySource(
                "https://jobs.example/roles/123?jobId=123",
                "https://jobs.example/roles/124?jobId=124"));
        assertFalse(BackupStatusValidator.sameOpportunitySource(
                "https://jobs.example/roles/123?jobId=123",
                "https://jobs.example/roles/123?jobId=124"));
        assertFalse(BackupStatusValidator.sameOpportunitySource(
                "https://jobs.example/Roles/123",
                "https://jobs.example/roles/123"));
    }

    @Test public void treatsMissingSourcesAsEqualButDoesNotGuessMalformedSources() {
        assertTrue(BackupStatusValidator.sameOpportunitySource(null, ""));
        assertFalse(BackupStatusValidator.sameOpportunitySource("", "https://jobs.example/role/1"));
        assertTrue(BackupStatusValidator.sameOpportunitySource(
                "not a valid url", "not a valid url"));
        assertFalse(BackupStatusValidator.sameOpportunitySource(
                "not a valid url", "not a valid url?utm_source=x"));
    }

    private static BackupStatusValidator.StatusEvent event(
            String id, String from, String to, long changedAt) {
        return new BackupStatusValidator.StatusEvent(id, from, to, changedAt);
    }
}
