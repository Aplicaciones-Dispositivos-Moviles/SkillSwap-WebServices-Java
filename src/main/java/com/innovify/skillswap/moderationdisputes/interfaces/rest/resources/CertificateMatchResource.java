package com.innovify.skillswap.moderationdisputes.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A certificate already registered by another account that coincides with the one under review, so the reviewer can
 * open both and compare them (US35). Blind review: it carries nothing about the account that owns it.
 *
 * @param certificateId     the certificate already registered
 * @param matchedBy         why it coincides: DuplicateFile (the same file, byte for byte), DuplicateCertificateNumber
 *                          and/or DuplicateVerificationCode
 * @param holderName        holder read by the OCR
 * @param institutionName   issuing institution
 * @param courseName        course or program
 * @param issueDate         issue date
 * @param certificateNumber certificate number
 * @param verificationCode  verification code
 * @param status            Unverified, Suspicious, Verified or Rejected
 * @param createdAt         when it was registered (UTC)
 * @param fileUrl           temporary signed URL to view its file (expires in 15 minutes); null when it could not be
 *                          signed
 */
public record CertificateMatchResource(
        int certificateId,
        @ArraySchema(schema = @Schema(allowableValues = {"DuplicateFile", "DuplicateCertificateNumber",
                "DuplicateVerificationCode"})) List<String> matchedBy,
        @Schema(nullable = true) String holderName,
        @Schema(nullable = true) String institutionName,
        @Schema(nullable = true) String courseName,
        @Schema(nullable = true) LocalDate issueDate,
        @Schema(nullable = true) String certificateNumber,
        @Schema(nullable = true) String verificationCode,
        String status,
        Instant createdAt,
        @Schema(nullable = true) String fileUrl) {
}
