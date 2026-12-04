package com.innovify.skillswap.moderationdisputes.application.fakes;

import com.innovify.skillswap.assessmentpeerreview.application.acl.VerifierProfileContextFacade;
import com.innovify.skillswap.assessmentpeerreview.application.acl.VerifierWorkload;
import com.innovify.skillswap.credentialverification.application.acl.CertificateEvidence;
import com.innovify.skillswap.credentialverification.application.acl.CertificateReviewOutcome;
import com.innovify.skillswap.credentialverification.application.acl.CertificateReviewView;
import com.innovify.skillswap.credentialverification.application.acl.CertificateSummary;
import com.innovify.skillswap.credentialverification.application.acl.CertificationDemandView;
import com.innovify.skillswap.credentialverification.application.acl.CredentialContextFacade;
import com.innovify.skillswap.reputation.application.acl.ReputationContextFacade;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** The other bounded contexts as Moderation &amp; Disputes sees them, set by each test. */
public final class FakeModerationFacades {

    private FakeModerationFacades() {
    }

    /** The available verifiers and their workload. */
    public static class Verifiers implements VerifierProfileContextFacade {

        private final List<VerifierWorkload> available = new ArrayList<>();
        private final Set<Integer> enabled = new HashSet<>();

        public Verifiers add(int userId, int openCases) {
            available.add(new VerifierWorkload(userId, openCases));
            enabled.add(userId);
            return this;
        }

        @Override
        public boolean updateRating(int verifierUserId, double rating) {
            return true;
        }

        @Override
        public boolean isEnabledVerifier(int userId) {
            return enabled.contains(userId);
        }

        @Override
        public boolean isFounder(int userId) {
            return false;
        }

        @Override
        public Set<Integer> findFounderUserIds() {
            return Set.of();
        }

        @Override
        public List<VerifierWorkload> getAvailableVerifiers() {
            return List.copyOf(available);
        }
    }

    /** Who is a Verificador senior. */
    public static class Reputation implements ReputationContextFacade {

        private final Set<Integer> seniors = new HashSet<>();
        private final List<Integer> sanctioned = new ArrayList<>();
        private RuntimeException sanctionFailure;

        public Reputation senior(int userId) {
            seniors.add(userId);
            return this;
        }

        /** The verifiers sanctioned so far, in order. */
        public List<Integer> sanctioned() {
            return sanctioned;
        }

        /** Makes every following sanction throw the given exception, as a failed save does. */
        public void failSanctionsWith(RuntimeException failure) {
            this.sanctionFailure = failure;
        }

        @Override
        public void applySanction(int verifierUserId) {
            if (sanctionFailure != null) {
                throw sanctionFailure;
            }
            sanctioned.add(verifierUserId);
        }

        @Override
        public boolean isSeniorVerifier(int userId) {
            return seniors.contains(userId);
        }

        @Override
        public java.util.OptionalInt reliabilityOf(int userId) {
            return java.util.OptionalInt.empty();
        }

        @Override
        public Set<Integer> findSeniorVerifiers(Collection<Integer> userIds) {
            return userIds.stream().filter(seniors::contains).collect(Collectors.toSet());
        }
    }

    /** Records the decisions applied to the certificates and answers the outcome set by the test. */
    public static class Credentials implements CredentialContextFacade {

        public record Decision(int certificateId, boolean authentic, String reason) {
        }

        private final List<Decision> decisions = new ArrayList<>();
        private CertificateReviewOutcome outcome = CertificateReviewOutcome.RESOLVED;

        public List<Decision> decisions() {
            return decisions;
        }

        public void answer(CertificateReviewOutcome outcome) {
            this.outcome = outcome;
        }

        @Override
        public List<CertificationDemandView> getMostFrequentCertifications(java.time.Instant from, java.time.Instant to,
                                                                            int limit) {
            return List.of();
        }

        @Override
        public List<CertificateSummary> getEvidenceCertificates(int ownerId) {
            return List.of();
        }

        @Override
        public List<CertificateEvidence> getValidatedCertificates(int ownerId) {
            return List.of();
        }

        @Override
        public Optional<CertificateEvidence> getCertificate(int certificateId) {
            return Optional.empty();
        }

        @Override
        public Optional<CertificateEvidence> reassessCertificateRisk(int certificateId) {
            return Optional.empty();
        }

        @Override
        public Optional<CertificateReviewView> getCertificateForReview(int certificateId) {
            return Optional.empty();
        }

        @Override
        public List<com.innovify.skillswap.credentialverification.application.acl.CertificateMatchView>
                getCertificateMatches(int certificateId) {
            return List.of();
        }

        @Override
        public CertificateReviewOutcome startCertificateReview(int certificateId) {
            return CertificateReviewOutcome.NOT_FOUND;
        }

        @Override
        public CertificateReviewOutcome resolveCertificateReview(int certificateId, boolean approved,
                                                                 String reason) {
            return CertificateReviewOutcome.NOT_FOUND;
        }

        @Override
        public CertificateReviewOutcome resolveSuspiciousCertificate(int certificateId, boolean authentic,
                                                                     String reason) {
            decisions.add(new Decision(certificateId, authentic, reason));
            return outcome;
        }
    }

    /** The verification cases of Assessment &amp; Peer Review that students can report. */
    public static class Cases implements com.innovify.skillswap.assessmentpeerreview.application.acl.VerificationCaseContextFacade {

        private final java.util.Map<Integer, com.innovify.skillswap.assessmentpeerreview.application.acl.ReportableCaseView>
                cases = new java.util.HashMap<>();

        public Cases add(com.innovify.skillswap.assessmentpeerreview.application.acl.ReportableCaseView view) {
            cases.put(view.caseId(), view);
            return this;
        }

        @Override
        public Optional<com.innovify.skillswap.assessmentpeerreview.application.acl.ReportableCaseView>
                getReportableCase(int caseId) {
            return Optional.ofNullable(cases.get(caseId));
        }

        private final java.util.Set<Integer> reported = new java.util.HashSet<>();

        /** The cases marked as reported. */
        public java.util.Set<Integer> reported() {
            return reported;
        }

        @Override
        public boolean markReported(int caseId) {
            var view = cases.get(caseId);
            return view != null && view.resolved() && reported.add(caseId);
        }
    }
}
