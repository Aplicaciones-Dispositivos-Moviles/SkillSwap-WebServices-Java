package com.innovify.skillswap.credentialverification.domain.model.aggregates;

import com.innovify.skillswap.credentialverification.domain.model.valueobjects.RiskAssessment;
import com.innovify.skillswap.credentialverification.domain.model.valueobjects.RiskLevel;
import com.innovify.skillswap.credentialverification.domain.model.valueobjects.VerificationMethod;
import com.innovify.skillswap.credentialverification.domain.model.valueobjects.VerificationStatus;
import com.innovify.skillswap.shared.domain.exceptions.DomainException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Certificate aggregate root. Centralizes the document uploaded by a student, the data extracted from it by
 * OCR on the mobile device, and the verification state resulting from the risk evaluation. It knows nothing
 * about issuer-specific logic (SUNEDU, Coursera, etc.).
 *
 * <p>Enums and the risk assessment are mapped to their columns by the auto-applied attribute converters of the
 * infrastructure layer.
 */
@Entity
@Table(name = "certificates")
public class Certificate {

    public static final int MAX_TEXT_LENGTH = 255;
    public static final int MAX_URL_LENGTH = 2048;
    public static final int MAX_QR_PAYLOAD_LENGTH = 4096;
    public static final int MAX_OCR_TEXT_LENGTH = 50000;
    public static final int MAX_RESOLUTION_NOTES_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @Column(name = "owner_id", nullable = false)
    private int ownerId;

    @Column(name = "holder_name", length = MAX_TEXT_LENGTH)
    private String holderName;

    @Column(name = "institution_name", length = MAX_TEXT_LENGTH)
    private String institutionName;

    @Column(name = "course_name", length = MAX_TEXT_LENGTH)
    private String courseName;

    @Column(name = "issue_date")
    private LocalDate issueDate;

    @Column(name = "duration_hours")
    private Integer durationHours;

    @Column(name = "certificate_number", length = MAX_TEXT_LENGTH)
    private String certificateNumber;

    @Column(name = "verification_code", length = MAX_TEXT_LENGTH)
    private String verificationCode;

    @Column(name = "verification_url", length = MAX_URL_LENGTH)
    private String verificationUrl;

    @Column(name = "qr_payload", length = MAX_QR_PAYLOAD_LENGTH)
    private String qrPayload;

    @Column(name = "ocr_text", nullable = false, columnDefinition = "text")
    private String ocrText = "";

    @Column(name = "file_hash", nullable = false, length = 64)
    private String fileHash;

    @Column(name = "storage_reference", nullable = false, length = 512)
    private String storageReference;

    @Column(name = "status", nullable = false, length = 20)
    private VerificationStatus status;

    @Column(name = "verification_method", nullable = false, length = 20)
    private VerificationMethod verificationMethod;

    // Only the score is stored: the risk level is always derived from it by the value object.
    @Column(name = "risk_score")
    private RiskAssessment riskAssessment;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    /** Whether the holder read by the OCR is not the registered name of the owner. */
    @Column(name = "holder_name_mismatch", nullable = false)
    private boolean holderNameMismatch;

    /** Why the Verificador senior rejected the certificate when resolving its dispute; null otherwise. */
    @Column(name = "resolution_notes", length = MAX_RESOLUTION_NOTES_LENGTH)
    private String resolutionNotes;

    /** Required by JPA. */
    protected Certificate() {
    }

    /**
     * Registers an uploaded document in the {@link VerificationStatus#PENDING} state, before the extracted
     * data and the risk assessment are applied.
     */
    public Certificate(int ownerId, String fileHash, String storageReference) {
        if (ownerId <= 0) {
            throw new DomainException("The certificate must belong to a valid user.");
        }
        if (fileHash == null || fileHash.isBlank()) {
            throw new DomainException("The file hash cannot be empty.");
        }
        if (storageReference == null || storageReference.isBlank()) {
            throw new DomainException("The storage reference cannot be empty.");
        }

        this.ownerId = ownerId;
        this.fileHash = fileHash.strip().toLowerCase(Locale.ROOT);
        this.storageReference = storageReference.strip();
        this.status = VerificationStatus.PENDING;
        this.verificationMethod = VerificationMethod.OCR_ONLY;
        this.createdAt = Instant.now();
    }

    /**
     * Completes the aggregate with the data read from the document. Every field is optional: the OCR may not
     * have been able to read some of them. Blank values are stored as null; the certificate number and
     * verification code are stored in uppercase so duplicates are detected regardless of case.
     *
     * @throws DomainException when the certificate is not pending or a value exceeds its maximum length
     */
    public Certificate applyExtractedData(String holderName, String institutionName, String courseName,
                                          LocalDate issueDate, Integer durationHours, String certificateNumber,
                                          String verificationCode, String verificationUrl, String qrPayload,
                                          String ocrText) {
        ensureStatus(VerificationStatus.PENDING, "Extracted data can only be applied to a pending certificate.");

        this.holderName = clean(holderName, MAX_TEXT_LENGTH, "holderName");
        this.institutionName = clean(institutionName, MAX_TEXT_LENGTH, "institutionName");
        this.courseName = clean(courseName, MAX_TEXT_LENGTH, "courseName");
        this.issueDate = issueDate;
        this.durationHours = durationHours;
        this.certificateNumber = upper(clean(certificateNumber, MAX_TEXT_LENGTH, "certificateNumber"));
        this.verificationCode = upper(clean(verificationCode, MAX_TEXT_LENGTH, "verificationCode"));
        this.verificationUrl = clean(verificationUrl, MAX_URL_LENGTH, "verificationUrl");
        this.qrPayload = clean(qrPayload, MAX_QR_PAYLOAD_LENGTH, "qrPayload");
        String cleanedOcrText = clean(ocrText, MAX_OCR_TEXT_LENGTH, "ocrText");
        this.ocrText = cleanedOcrText == null ? "" : cleanedOcrText;
        return this;
    }

    /**
     * Whether the extracted data shows OCR inconsistencies: the holder, institution, course or issue date
     * could not be read, the issue date is in the future, or the duration is not positive.
     *
     * @param today the current date, received as a parameter to keep the domain deterministic
     */
    public boolean hasOcrInconsistencies(LocalDate today) {
        return holderName == null
                || institutionName == null
                || courseName == null
                || issueDate == null
                || issueDate.isAfter(today)
                || (durationHours != null && durationHours <= 0);
    }

    /**
     * Records that the holder read from the document is not the registered name of the owner, which the risk
     * evaluation must then take into account.
     *
     * @throws DomainException when the certificate is not pending or has no holder to compare
     */
    public Certificate flagHolderNameMismatch() {
        ensureStatus(VerificationStatus.PENDING, "Only a pending certificate can be compared with its owner.");
        if (holderName == null) {
            throw new DomainException("A certificate without a holder cannot differ from its owner.");
        }
        this.holderNameMismatch = true;
        return this;
    }

    /**
     * Assigns the risk evaluation (R4): a low-risk certificate is accepted on its own ({@link VerificationStatus#VERIFIED}
     * by the OCR, with no verifier); a medium-risk one stays {@link VerificationStatus#UNVERIFIED} until it is linked
     * to a node and a verifier reviews it; a high-risk one is {@link VerificationStatus#SUSPICIOUS} and goes to a
     * Verificador senior.
     *
     * @throws DomainException when the certificate is not pending
     */
    public Certificate assessRisk(RiskAssessment riskAssessment) {
        ensureStatus(VerificationStatus.PENDING, "Risk can only be assessed on a pending certificate.");
        applyRisk(riskAssessment);
        return this;
    }

    /**
     * Whether it was stored Unverified before risk routing (R4) existed and is not a medium-risk certificate waiting
     * for its case: its risk has to be calculated again before it can be used.
     */
    public boolean needsRiskReassessment() {
        return status == VerificationStatus.UNVERIFIED && !requiresReview();
    }

    /**
     * Calculates the risk again of a certificate stored before R4, with today's data, and routes it like a new one:
     * low risk is Verified, medium risk waits for its case and high risk is Suspicious.
     *
     * @throws DomainException when the certificate does not need a reassessment
     */
    public Certificate reassessRisk(RiskAssessment riskAssessment, boolean holderNameMismatch) {
        if (!needsRiskReassessment()) {
            throw new DomainException("Only an unverified certificate stored before risk routing can be reassessed.");
        }
        if (holderNameMismatch) {
            this.holderNameMismatch = true;
        }
        applyRisk(riskAssessment);
        return this;
    }

    private void applyRisk(RiskAssessment riskAssessment) {
        this.riskAssessment = riskAssessment;
        switch (riskAssessment.level()) {
            case HIGH_RISK -> this.status = VerificationStatus.SUSPICIOUS;
            case REVIEW -> this.status = VerificationStatus.UNVERIFIED;
            case LOW_RISK -> {
                this.status = VerificationStatus.VERIFIED;
                this.verifiedAt = Instant.now();
            }
        }
    }

    /** Whether it is a medium-risk certificate still waiting to be reviewed as a case: Unverified with risk Review. */
    public boolean requiresReview() {
        return status == VerificationStatus.UNVERIFIED && riskAssessment != null
                && riskAssessment.level() == RiskLevel.REVIEW;
    }

    /**
     * A medium-risk certificate was linked to a node and goes to a verifier as a case (R4).
     *
     * @throws DomainException when it is not an Unverified certificate of medium risk
     */
    public Certificate startReview() {
        if (!requiresReview()) {
            throw new DomainException("Only an unverified certificate of medium risk can be reviewed as a case.");
        }
        this.status = VerificationStatus.UNDER_REVIEW;
        return this;
    }

    /**
     * Applies the decision of the verifier of the case of a medium-risk certificate: approved moves it to
     * {@link VerificationStatus#VERIFIED}, otherwise to {@link VerificationStatus#REJECTED}, keeping why.
     *
     * @throws DomainException when the certificate is not under review or the notes are too long
     */
    public Certificate resolveReview(boolean approved, String resolutionNotes) {
        ensureStatus(VerificationStatus.UNDER_REVIEW, "Only a certificate under review can be resolved as a case.");
        String notes = approved ? null : clean(resolutionNotes, MAX_RESOLUTION_NOTES_LENGTH, "The resolution notes");
        this.status = approved ? VerificationStatus.VERIFIED : VerificationStatus.REJECTED;
        this.verificationMethod = VerificationMethod.MANUAL;
        this.verifiedAt = Instant.now();
        this.resolutionNotes = notes;
        return this;
    }

    /**
     * Applies the decision of the verifier who reviews an escalated certificate, moving it to
     * {@link VerificationStatus#VERIFIED} or {@link VerificationStatus#REJECTED}.
     *
     * @throws DomainException when the certificate is not suspicious
     */
    public Certificate resolveDispute(boolean isAuthentic) {
        return resolveDispute(isAuthentic, null);
    }

    /**
     * Applies the decision of the verifier and, when the certificate is rejected, keeps their observations so the
     * student knows why. The notes of a certificate upheld as authentic are not kept.
     *
     * @param resolutionNotes why it was rejected (optional, up to {@value #MAX_RESOLUTION_NOTES_LENGTH} characters)
     * @throws DomainException when the certificate is not suspicious or the notes are too long
     */
    public Certificate resolveDispute(boolean isAuthentic, String resolutionNotes) {
        ensureStatus(VerificationStatus.SUSPICIOUS, "Only a suspicious certificate can be resolved.");
        String notes = isAuthentic
                ? null
                : clean(resolutionNotes, MAX_RESOLUTION_NOTES_LENGTH, "The resolution notes");

        this.status = isAuthentic ? VerificationStatus.VERIFIED : VerificationStatus.REJECTED;
        this.verificationMethod = VerificationMethod.MANUAL;
        this.verifiedAt = Instant.now();
        this.resolutionNotes = notes;
        return this;
    }

    private void ensureStatus(VerificationStatus expected, String message) {
        if (status != expected) {
            throw new DomainException(message);
        }
    }

    private static String clean(String value, int maxLength, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.length() > maxLength) {
            throw new DomainException("%s cannot exceed %d characters.".formatted(field, maxLength));
        }
        return trimmed;
    }

    private static String upper(String value) {
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }

    /** Null until the certificate is persisted. */
    public Integer getId() {
        return id;
    }

    public int getOwnerId() {
        return ownerId;
    }

    public String getHolderName() {
        return holderName;
    }

    public String getInstitutionName() {
        return institutionName;
    }

    public String getCourseName() {
        return courseName;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public Integer getDurationHours() {
        return durationHours;
    }

    public String getCertificateNumber() {
        return certificateNumber;
    }

    public String getVerificationCode() {
        return verificationCode;
    }

    public String getVerificationUrl() {
        return verificationUrl;
    }

    public String getQrPayload() {
        return qrPayload;
    }

    public String getOcrText() {
        return ocrText;
    }

    public String getFileHash() {
        return fileHash;
    }

    public String getStorageReference() {
        return storageReference;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public VerificationMethod getVerificationMethod() {
        return verificationMethod;
    }

    /** Null until the risk is assessed. */
    public RiskAssessment getRiskAssessment() {
        return riskAssessment;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Null until a verifier resolves the certificate. */
    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    /** Whether the holder read by the OCR is not the registered name of the owner. */
    public boolean hasHolderNameMismatch() {
        return holderNameMismatch;
    }

    /** Why the Verificador senior rejected the certificate; null when it was not rejected or no reason was given. */
    public String getResolutionNotes() {
        return resolutionNotes;
    }
}
