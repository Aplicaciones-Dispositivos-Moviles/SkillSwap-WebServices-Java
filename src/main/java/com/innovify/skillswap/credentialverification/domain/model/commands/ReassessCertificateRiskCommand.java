package com.innovify.skillswap.credentialverification.domain.model.commands;

/**
 * A certificate stored Unverified before risk routing (R4) is about to be used: its risk is calculated again with
 * today's data so it follows the same rules as a new one.
 *
 * @param certificateId the certificate to reassess; one that does not need it is left as it is
 */
public record ReassessCertificateRiskCommand(int certificateId) {
}
