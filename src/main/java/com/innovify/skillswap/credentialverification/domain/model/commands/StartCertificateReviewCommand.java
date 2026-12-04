package com.innovify.skillswap.credentialverification.domain.model.commands;

/**
 * A medium-risk certificate was linked to a node and a verifier will review it as a case (R4).
 *
 * @param certificateId the certificate, Unverified with medium risk (Review)
 */
public record StartCertificateReviewCommand(int certificateId) {
}
