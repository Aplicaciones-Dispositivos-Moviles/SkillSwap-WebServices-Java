package com.innovify.skillswap.credentialverification.application.acl;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Anti-corruption facade through which other bounded contexts read Credential Verification data, without
 * depending on its aggregates or repositories.
 */
public interface CredentialContextFacade {

    /**
     * The certificates of a student that can support a skill as evidence: those that are neither suspicious
     * nor rejected. Ordered by id, so the oldest certificate comes first.
     */
    List<CertificateSummary> getEvidenceCertificates(int ownerId);

    /**
     * The certificates of a student that a verifier validated (Verified), which count as the skills they cover
     * already demonstrated. Ordered by id, so the oldest certificate comes first.
     */
    List<CertificateEvidence> getValidatedCertificates(int ownerId);

    /** A certificate, whatever its owner and status; empty when it does not exist. */
    Optional<CertificateEvidence> getCertificate(int certificateId);

    /** The data a verifier reviews to decide on a certificate; empty when it does not exist. */
    Optional<CertificateReviewView> getCertificateForReview(int certificateId);

    /**
     * The certificates of other accounts that share the file hash, the certificate number or the verification code
     * with this one, whatever their status, so the reviewer can compare them. Each appears once with every reason it
     * matches; from the oldest to the newest, at most a few. Nothing about their owners. Empty when the certificate
     * does not exist or nothing matches.
     */
    List<CertificateMatchView> getCertificateMatches(int certificateId);

    /**
     * Applies the decision of the verifier on a suspicious certificate: authentic moves it to Verified, otherwise
     * to Rejected. The reason is the observation of the reviewer, sent to the student with the push notification
     * of a rejection (ignored when authentic). It joins the transaction of the caller, if any, and never throws: a
     * failure is reported.
     */
    CertificateReviewOutcome resolveSuspiciousCertificate(int certificateId, boolean authentic, String reason);

    /**
     * The certifications most uploaded: the courses of the certificates created from {@code from} (inclusive) until
     * {@code to} (exclusive), grouped by name ignoring letter case and extra spaces. The rejected certificates and
     * the ones without a course name are left out. The most frequent first, ties by name. Empty for an empty period or
     * a limit under 1.
     */
    List<CertificationDemandView> getMostFrequentCertifications(Instant from, Instant to, int limit);
}
