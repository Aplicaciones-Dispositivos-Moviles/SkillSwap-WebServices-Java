package com.innovify.skillswap.credentialverification.application.acl;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A certificate of another account that shares the file, the number or the code with the certificate under review,
 * so the reviewer can compare both. Blind review: nothing about the account that owns it (no owner id, username or
 * name), only the data of the certificate.
 *
 * @param certificateId     the certificate already registered
 * @param matchedBy         why it matches: {@value #DUPLICATE_FILE}, {@value #DUPLICATE_CERTIFICATE_NUMBER} and/or
 *                          {@value #DUPLICATE_VERIFICATION_CODE}, in that order
 * @param holderName        holder read by the OCR
 * @param institutionName   issuing institution
 * @param courseName        course or program
 * @param issueDate         issue date
 * @param certificateNumber certificate number
 * @param verificationCode  verification code
 * @param status            Pending, Unverified, Suspicious, Verified or Rejected
 * @param createdAt         when it was registered (UTC)
 * @param fileUrl           temporary signed URL to view the file; null when it could not be signed
 */
public record CertificateMatchView(int certificateId, List<String> matchedBy, String holderName,
                                   String institutionName, String courseName, LocalDate issueDate,
                                   String certificateNumber, String verificationCode, String status,
                                   Instant createdAt, String fileUrl) {

    public static final String DUPLICATE_FILE = "DuplicateFile";
    public static final String DUPLICATE_CERTIFICATE_NUMBER = "DuplicateCertificateNumber";
    public static final String DUPLICATE_VERIFICATION_CODE = "DuplicateVerificationCode";

    public CertificateMatchView {
        matchedBy = List.copyOf(matchedBy);
    }
}
