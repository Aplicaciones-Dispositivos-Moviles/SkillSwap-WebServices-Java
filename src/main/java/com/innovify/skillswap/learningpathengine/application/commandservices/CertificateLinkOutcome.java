package com.innovify.skillswap.learningpathengine.application.commandservices;

import com.innovify.skillswap.learningpathengine.domain.model.aggregates.LearningPath;

/**
 * A certificate associated with a node because it covers its skill.
 *
 * @param path          the path, saved
 * @param pathNodeId    the node the certificate is now linked to
 * @param certificateId the certificate
 * @param affinity      the affinity between the certificate and the skill of the node (at least the threshold)
 * @param certificateStatus  what the link did to the certificate (R4): Verified (low risk, the node is completed),
 *                           UnderReview (medium risk, a verifier reviews it as a case) or Unverified (only linked)
 * @param verificationCaseId the case opened for a medium-risk certificate; null otherwise
 */
public record CertificateLinkOutcome(LearningPath path, int pathNodeId, int certificateId, double affinity,
                                     String certificateStatus, Integer verificationCaseId) {

    /** A certificate that was only linked, as evidence. */
    public CertificateLinkOutcome(LearningPath path, int pathNodeId, int certificateId, double affinity) {
        this(path, pathNodeId, certificateId, affinity, "Unverified", null);
    }
}
