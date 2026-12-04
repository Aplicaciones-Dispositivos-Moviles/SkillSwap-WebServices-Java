package com.innovify.skillswap.credentialverification.application.commandservices;

import com.innovify.skillswap.credentialverification.domain.model.aggregates.Certificate;
import com.innovify.skillswap.credentialverification.domain.model.commands.ReassessCertificateRiskCommand;
import com.innovify.skillswap.credentialverification.domain.model.commands.ResolveCertificateDisputeCommand;
import com.innovify.skillswap.credentialverification.domain.model.commands.ResolveCertificateReviewCommand;
import com.innovify.skillswap.credentialverification.domain.model.commands.StartCertificateReviewCommand;
import com.innovify.skillswap.credentialverification.domain.model.commands.UploadCertificateCommand;
import com.innovify.skillswap.shared.application.Result;

/** Certificate command service interface. */
public interface CertificateCommandService {

    /**
     * Validates the file, stores it, evaluates the risk and registers the certificate. When the same owner
     * already uploaded the file, fails with {@code DUPLICATE_FILE} and the id of the existing certificate in
     * the details ({@code existingCertificateId}).
     */
    Result<Certificate> handle(UploadCertificateCommand command);

    /** Applies the verifier's decision on a suspicious certificate. */
    Result<Certificate> handle(ResolveCertificateDisputeCommand command);

    /**
     * A medium-risk certificate goes to a verifier as a case (R4): Unverified to UnderReview. Fails with
     * {@code INVALID_STATUS_TRANSITION} for any other certificate.
     */
    Result<Certificate> handle(StartCertificateReviewCommand command);

    /**
     * Calculates again the risk of a certificate stored Unverified before risk routing (R4) and routes it like a new
     * one. A certificate that does not need it is returned unchanged.
     */
    Result<Certificate> handle(ReassessCertificateRiskCommand command);

    /**
     * Applies the decision of the verifier of the case of a medium-risk certificate (R4): Verified or Rejected. The
     * student is notified, and a verified certificate is evidence for the Learning Path Engine.
     */
    Result<Certificate> handle(ResolveCertificateReviewCommand command);
}
