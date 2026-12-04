package com.innovify.skillswap.credentialverification.domain.model.commands;

/**
 * The verifier of the case of a medium-risk certificate decided on it (R4).
 *
 * @param certificateId   the certificate under review
 * @param approved        true to verify it, false to reject it
 * @param rejectionReason why it was rejected (optional, cut to {@link ResolveCertificateDisputeCommand#MAX_REASON_LENGTH}
 *                        characters); it is included in the push notification sent to the student
 */
public record ResolveCertificateReviewCommand(int certificateId, boolean approved, String rejectionReason) {
}
