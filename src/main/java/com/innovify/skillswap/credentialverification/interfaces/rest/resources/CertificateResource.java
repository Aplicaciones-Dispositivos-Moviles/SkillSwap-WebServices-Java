package com.innovify.skillswap.credentialverification.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Certificate resource for the REST API. The file hash, the storage reference, the OCR text, the QR payload and
 * the numeric risk score are deliberately not part of it.
 *
 * @param id                the unique identifier of the certificate
 * @param ownerId           the student who owns the certificate
 * @param holderName        holder name
 * @param institutionName   issuing institution
 * @param courseName        course or program name
 * @param issueDate         issue date
 * @param durationHours     duration in hours
 * @param certificateNumber certificate number
 * @param verificationCode  verification code
 * @param verificationUrl   official verification URL
 * @param status            by risk (R4): Verified (low risk, accepted on its own), Unverified (medium risk, until it
 *                          is linked to a node), UnderReview (medium risk, a verifier reviews it as a case),
 *                          Suspicious (high risk, a senior verifier reviews it), or Rejected
 * @param verificationMethod OcrOnly or Manual in the implemented scope
 * @param riskLevel         LowRisk, Review or HighRisk
 * @param createdAt         when the certificate was registered (UTC)
 * @param verifiedAt        when a verifier resolved it (UTC), if ever
 * @param fileUrl           temporary signed URL to view the file (expires in 15 minutes)
 * @param holderNameMismatch whether the holder is not the registered name of the owner (the certificate is then
 *                          suspicious and escalated to a verifier)
 * @param resolutionNotes   why the Verificador senior rejected it when resolving its dispute (US35); null when it
 *                          was not rejected that way. The reasons it was suspicious are not exposed
 */
public record CertificateResource(
        int id,
        int ownerId,
        String holderName,
        String institutionName,
        String courseName,
        LocalDate issueDate,
        Integer durationHours,
        String certificateNumber,
        String verificationCode,
        String verificationUrl,
        @io.swagger.v3.oas.annotations.media.Schema(allowableValues = {"Unverified", "UnderReview", "Suspicious",
                "Verified", "Rejected"}) String status,
        String verificationMethod,
        String riskLevel,
        Instant createdAt,
        Instant verifiedAt,
        String fileUrl,
        boolean holderNameMismatch,
        @Schema(nullable = true) String resolutionNotes) {
}
