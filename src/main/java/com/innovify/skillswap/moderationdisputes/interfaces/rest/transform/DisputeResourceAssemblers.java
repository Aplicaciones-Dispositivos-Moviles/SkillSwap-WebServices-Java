package com.innovify.skillswap.moderationdisputes.interfaces.rest.transform;

import com.innovify.skillswap.credentialverification.application.acl.CertificateMatchView;
import com.innovify.skillswap.credentialverification.application.acl.CertificateReviewView;
import com.innovify.skillswap.moderationdisputes.domain.model.aggregates.Dispute;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.resources.CertificateEvidenceResource;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.resources.CertificateMatchResource;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.resources.DisputeEvidenceResource;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.resources.DisputeResource;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.resources.UserReportResource;
import java.util.List;

/** Converts the Moderation &amp; Disputes model into REST resources. */
public final class DisputeResourceAssemblers {

    private DisputeResourceAssemblers() {
    }

    public static DisputeResource toResource(Dispute dispute) {
        return new DisputeResource(dispute.getId(), dispute.getSourceType().value(), dispute.getSourceReferenceId(),
                dispute.getReason(), dispute.getStatus().value(),
                dispute.getOutcome() == null ? null : dispute.getOutcome().value(), dispute.getResolutionNotes(),
                dispute.getAssignedVerifierUserId(), dispute.isAssignedToSenior(), dispute.getAssignedAt(),
                dispute.getRaisedAt(), dispute.getResolvedAt(),
                dispute.isUserReport() ? dispute.getSourceReferenceId() : null,
                dispute.isUserReport() ? dispute.getRespondentUserId() : null,
                dispute.getReportedDecision(), dispute.getReportedNotes());
    }

    /** The report as its student sees it: without the reviewer nor the rest of the dispute. */
    public static UserReportResource toUserReportResource(Dispute dispute) {
        return new UserReportResource(dispute.getId(), dispute.getStatus().value(), dispute.getSourceReferenceId(),
                dispute.getReason());
    }

    public static DisputeEvidenceResource toResource(Dispute dispute, CertificateReviewView certificate,
                                                     List<CertificateMatchView> matches) {
        return new DisputeEvidenceResource(toResource(dispute),
                certificate == null ? null : new CertificateEvidenceResource(certificate.id(),
                        certificate.holderName(), certificate.institutionName(), certificate.courseName(),
                        certificate.issueDate(), certificate.certificateNumber(), certificate.verificationCode(),
                        certificate.verificationUrl(), certificate.status(), certificate.riskLevel(),
                        certificate.holderNameMismatch(), certificate.createdAt(), certificate.fileUrl(),
                        certificate.holderNameComparison()),
                matches == null ? List.of() : matches.stream().map(DisputeResourceAssemblers::toResource).toList());
    }

    public static CertificateMatchResource toResource(CertificateMatchView match) {
        return new CertificateMatchResource(match.certificateId(), match.matchedBy(), match.holderName(),
                match.institutionName(), match.courseName(), match.issueDate(), match.certificateNumber(),
                match.verificationCode(), match.status(), match.createdAt(), match.fileUrl());
    }
}
