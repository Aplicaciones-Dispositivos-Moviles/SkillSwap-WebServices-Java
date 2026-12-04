package com.innovify.skillswap.assessmentpeerreview.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeDomainEventPublisher;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeVerificationCaseRepository;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeVerifierProfileRepository;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.TestMessages;
import com.innovify.skillswap.assessmentpeerreview.application.internal.CaseAssignmentServiceImpl;
import com.innovify.skillswap.assessmentpeerreview.domain.model.AssessmentPeerReviewError;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerificationCase;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.UpdateVerifierAvailabilityCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.CaseStatus;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.CaseType;
import com.innovify.skillswap.assessmentpeerreview.domain.services.DefaultVerifierMatcher;
import com.innovify.skillswap.shared.application.Result;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionOperations;

/** User 2 is a verifier of "http-basics" (the profile is created by the approved final demonstration). */
class VerifierProfileCommandServiceImplTest {

    private static final String SKILL = "http-basics";

    private final FakeVerifierProfileRepository profiles = new FakeVerifierProfileRepository();
    private final FakeVerificationCaseRepository cases = new FakeVerificationCaseRepository();
    /** The assignments announced to the verifiers, kept apart from the events of the service under test. */
    private final FakeDomainEventPublisher assignments = new FakeDomainEventPublisher();
    private VerifierProfileCommandServiceImpl service;

    @BeforeEach
    void setUp() {
        LocaleContextHolder.setLocale(Locale.US);
        service = new VerifierProfileCommandServiceImpl(profiles,
                new CaseAssignmentServiceImpl(profiles, cases, new DefaultVerifierMatcher(), assignments),
                TransactionOperations.withoutTransaction(), TestMessages.source());
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    private Result<VerifierProfile> setAvailability(boolean available) {
        return service.handle(new UpdateVerifierAvailabilityCommand(2, available));
    }

    private static void assertFailure(Result<?> result, AssessmentPeerReviewError expected) {
        assertThat(result.isFailure()).isTrue();
        assertThat(result.error()).isEqualTo(expected);
        assertThat(result.message()).isNotBlank();
    }

    // ---------- Availability ----------

    @Test
    void setAvailability_switchesItOff() {
        profiles.save(new VerifierProfile(2, SKILL));

        Result<VerifierProfile> result = setAvailability(false);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.value().isAvailable()).isFalse();
    }

    @Test
    void setAvailability_switchedOn_assignsThePendingCases() {
        profiles.save(new VerifierProfile(2, SKILL).setAvailability(false));
        VerificationCase pending = cases.save(new VerificationCase(1, 1, 10, SKILL, CaseType.QUIZ));

        Result<VerifierProfile> result = setAvailability(true);

        assertThat(result.value().isAvailable()).isTrue();
        assertThat(pending.getStatus()).isEqualTo(CaseStatus.ASSIGNED);
        assertThat(pending.getVerifierUserId()).isEqualTo(2);
    }

    @Test
    void setAvailability_switchedOff_keepsTheCasesAlreadyAssigned() {
        profiles.save(new VerifierProfile(2, SKILL));
        VerificationCase assigned = cases.save(new VerificationCase(1, 1, 10, SKILL, CaseType.QUIZ).assignVerifier(2));

        setAvailability(false);

        assertThat(assigned.getStatus()).isEqualTo(CaseStatus.ASSIGNED);
        assertThat(assigned.getVerifierUserId()).isEqualTo(2);
    }

    @Test
    void setAvailability_withoutAProfile_failsWithNotAVerifier() {
        assertFailure(setAvailability(true), AssessmentPeerReviewError.NOT_A_VERIFIER);
    }

    @Test
    void setAvailability_withARevokedProfile_failsWithNotAVerifier() {
        profiles.save(new VerifierProfile(2, SKILL).revoke());

        assertFailure(setAvailability(true), AssessmentPeerReviewError.NOT_A_VERIFIER);
    }

    @Test
    void setAvailability_whenPersistenceFails_failsWithDatabaseError() {
        profiles.save(new VerifierProfile(2, SKILL));
        profiles.failOnSave(new DataIntegrityViolationException("failure"));

        assertFailure(setAvailability(false), AssessmentPeerReviewError.DATABASE_ERROR);
    }
}
