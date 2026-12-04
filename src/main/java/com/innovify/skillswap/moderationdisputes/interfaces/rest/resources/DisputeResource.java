package com.innovify.skillswap.moderationdisputes.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * A dispute. For a certificate review the parties (whose certificate it is) are deliberately not part of it, so the
 * review stays blind; a report names the reported verifier, whose decision is under review, but never the student.
 *
 * @param id                     the dispute
 * @param sourceType             CertificateReview (a suspicious certificate) or UserReport (a student reports the
 *                               decision of a verifier)
 * @param sourceReferenceId      the certificate under review, or the reported verification case
 * @param reason                 the rules that made the certificate suspicious, e.g. "DuplicateFile,
 *                               HolderNameMismatch", or why the student reports the decision
 * @param status                 Pending or Resolved
 * @param outcome                Upheld (legitimate) or Overturned (fraudulent) for a certificate; Dismissed or
 *                               Sanctioned for a report; null until resolved
 * @param resolutionNotes       the observations of the reviewer; null until resolved
 * @param assignedVerifierUserId the reviewer; null while nobody is available
 * @param assignedToSenior       whether the reviewer is a Verificador senior (false when no senior was available)
 * @param assignedAt             when it was assigned (UTC)
 * @param raisedAt               when it was opened (UTC)
 * @param resolvedAt             when it was resolved (UTC)
 * @param verificationCaseId     for a report, the reported case; null for a certificate review
 * @param reportedVerifierUserId for a report, the verifier whose decision is reported; null otherwise
 * @param reportedDecision       for a report, the decision reported (Approved or Rejected); null otherwise
 * @param reportedNotes          for a report, the notes of the reported verifier; null otherwise
 */
public record DisputeResource(int id,
                              @Schema(allowableValues = {"CertificateReview", "VerifierDecisionAppeal", "UserReport"})
                              String sourceType,
                              int sourceReferenceId, String reason,
                              @Schema(allowableValues = {"Pending", "Resolved"}) String status,
                              @Schema(allowableValues = {"Upheld", "Overturned", "Dismissed", "Sanctioned"},
                                      nullable = true) String outcome,
                              String resolutionNotes, Integer assignedVerifierUserId,
                              boolean assignedToSenior, Instant assignedAt, Instant raisedAt, Instant resolvedAt,
                              @Schema(nullable = true) Integer verificationCaseId,
                              @Schema(nullable = true) Integer reportedVerifierUserId,
                              @Schema(allowableValues = {"Approved", "Rejected"}, nullable = true)
                              String reportedDecision,
                              @Schema(nullable = true) String reportedNotes) {
}
