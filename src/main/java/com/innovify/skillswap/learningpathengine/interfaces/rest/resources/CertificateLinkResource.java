package com.innovify.skillswap.learningpathengine.interfaces.rest.resources;

/**
 * A certificate associated with a node because it covers the skill of the node.
 *
 * @param pathNodeId        the node
 * @param certificateId     the certificate, now linked to the node
 * @param affinity          affinity between the certificate and the skill of the node (0 to 1)
 * @param threshold         the minimum affinity for a certificate to cover a skill
 * @param assessmentEnabled whether the practical assessment of the node can be requested now (the node is
 *                          available and the path active); a locked node needs its prerequisites first
 * @param node              the node with its new state
 * @param certificateStatus what the link did to the certificate (R4): Verified (low risk: the node is completed),
 *                          UnderReview (medium risk: a verifier reviews it as a case of type Certificate) or
 *                          Unverified (only linked as evidence)
 * @param verificationCaseId the case opened for a medium-risk certificate; null otherwise
 */
public record CertificateLinkResource(
        int pathNodeId,
        int certificateId,
        double affinity,
        double threshold,
        boolean assessmentEnabled,
        PathNodeResource node,
        @io.swagger.v3.oas.annotations.media.Schema(allowableValues = {"Verified", "UnderReview", "Unverified"})
        String certificateStatus,
        @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Integer verificationCaseId) {
}
