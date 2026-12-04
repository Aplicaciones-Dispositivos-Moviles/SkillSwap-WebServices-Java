package com.innovify.skillswap.assessmentpeerreview.application.acl;

/**
 * What happened when a medium-risk certificate was sent to a verifier as a case (R4).
 *
 * @param outcome the result
 * @param caseId  the case opened (or already opened for the certificate); null otherwise
 */
public record CertificateCaseOpening(Outcome outcome, Integer caseId) {

    public enum Outcome {
        /** The case is open: assigned to a verifier of the skill, or pending until one is available. */
        OPENED,
        /** The student already has an open case on the node (a failed quiz or a mini-project under review). */
        NODE_HAS_OPEN_CASE
    }

    public boolean opened() {
        return outcome == Outcome.OPENED;
    }
}
