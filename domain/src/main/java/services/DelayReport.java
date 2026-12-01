package services;

/**
 * Counts the outcomes of one delay-handling pass.
 *
 * @param reassignedCount the number of late assigned orders reassigned
 * @param markedDelayedCount the number of picked-up orders marked delayed
 * @param failedReassignmentCount the number of late assigned orders that
 *        could not be reassigned
 */
public record DelayReport(
        int reassignedCount,
        int markedDelayedCount,
        int failedReassignmentCount) {

    /**
     * Creates an immutable delay report.
     *
     * @param reassignedCount the number of late assigned orders reassigned
     * @param markedDelayedCount the number of picked-up orders marked delayed
     * @param failedReassignmentCount the number of late assigned orders that
     *        could not be reassigned
     * @throws IllegalArgumentException if any count is negative
     */
    public DelayReport {
        if (reassignedCount < 0
                || markedDelayedCount < 0
                || failedReassignmentCount < 0) {
            throw new IllegalArgumentException("delay counts cannot be negative");
        }
    }
}
