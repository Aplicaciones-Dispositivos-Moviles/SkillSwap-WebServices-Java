package com.innovify.skillswap.assessmentpeerreview.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeDomainEventPublisher;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeFinalDemonstrationRepository;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeLearningPathContextFacade;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeVerificationCaseRepository;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeVerifierProfileRepository;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.TestMessages;
import com.innovify.skillswap.assessmentpeerreview.application.internal.DemonstrationAssignmentServiceImpl;
import com.innovify.skillswap.assessmentpeerreview.domain.model.AssessmentPeerReviewError;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.FinalDemonstration;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.CancelFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.ExpireFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.StartFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.events.FinalDemonstrationCancelled;
import com.innovify.skillswap.assessmentpeerreview.domain.model.events.FinalDemonstrationStarted;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.DemonstrationModality;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.DemonstrationStatus;
import com.innovify.skillswap.assessmentpeerreview.domain.services.DefaultVerifierMatcher;
import com.innovify.skillswap.shared.application.Result;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

/** The path 5 of student 1 is completed and has the skills "java" and "sql"; verifier 9 is enabled in "java". */
class FinalDemonstrationCommandServiceImplTest {

    private static final int STUDENT = 1;
    private static final int PATH = 5;
    private static final int VERIFIER = 9;

    private final FakeFinalDemonstrationRepository demonstrations = new FakeFinalDemonstrationRepository();
    private final FakeLearningPathContextFacade learningPath = new FakeLearningPathContextFacade();
    private final FakeVerifierProfileRepository profiles = new FakeVerifierProfileRepository();
    private final FakeVerificationCaseRepository cases = new FakeVerificationCaseRepository();
    private final FakeDomainEventPublisher events = new FakeDomainEventPublisher();
    private final AtomicInteger transactions = new AtomicInteger();
    private FinalDemonstrationCommandServiceImpl service;

    @BeforeEach
    void setUp() {
        LocaleContextHolder.setLocale(Locale.US);
        TransactionOperations counting = new TransactionOperations() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                transactions.incrementAndGet();
                return TransactionOperations.withoutTransaction().execute(action);
            }
        };
        service = new FinalDemonstrationCommandServiceImpl(demonstrations, learningPath,
                new DemonstrationAssignmentServiceImpl(profiles, cases, demonstrations, new DefaultVerifierMatcher()),
                events, counting, TestMessages.source());
        learningPath.addPath(PATH, STUDENT, true, "java", "sql");
        profiles.save(new VerifierProfile(VERIFIER, "java"));
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    private static Instant inDays(int days) {
        return Instant.now().plus(Duration.ofDays(days));
    }

    private Result<FinalDemonstration> start() {
        return service.handle(new StartFinalDemonstrationCommand(STUDENT, PATH,
                DemonstrationModality.ADVANCED_PROJECT));
    }

    /** A demonstration of the path whose deadline already passed without a video, still stored as Scheduled. */
    private FinalDemonstration overdue() {
        return demonstrations.save(new FinalDemonstration(STUDENT, PATH, "java", VERIFIER,
                DemonstrationModality.SUPERVISED_EXAM, Instant.now().minus(Duration.ofHours(25)), "Solve it."));
    }

    private void assertFailure(Result<?> result, AssessmentPeerReviewError expected) {
        assertThat(result.isFailure()).isTrue();
        assertThat(result.error()).isEqualTo(expected);
        assertThat(result.message()).isNotBlank().isNotEqualTo(expected.name());
    }

    // ---------- Start (US28, R5) ----------

    @Test
    void start_ofACompletedPath_assignsAnEnabledVerifierStartsNowAndPublishesTheEvent() {
        Instant before = Instant.now().minusMillis(1);

        Result<FinalDemonstration> result = start();

        assertThat(result.isSuccess()).isTrue();
        FinalDemonstration demonstration = result.value();
        assertThat(demonstration.getId()).isNotNull();
        assertThat(demonstration.getStudentId()).isEqualTo(STUDENT);
        assertThat(demonstration.getLearningPathId()).isEqualTo(PATH);
        assertThat(demonstration.getVerifierUserId()).isEqualTo(VERIFIER);
        assertThat(demonstration.getSkillTag()).isEqualTo("java");
        assertThat(demonstration.getModality()).isEqualTo(DemonstrationModality.ADVANCED_PROJECT);
        assertThat(demonstration.getStatus()).isEqualTo(DemonstrationStatus.SCHEDULED);
        assertThat(demonstration.getStartedAt()).isAfter(before).isBeforeOrEqualTo(Instant.now());
        assertThat(demonstration.getDueAt()).isEqualTo(demonstration.getStartedAt().plus(Duration.ofDays(3)));
        assertThat(events.published()).containsExactly(new FinalDemonstrationStarted(demonstration.getId(),
                STUDENT, VERIFIER, "java", demonstration.getStartedAt(), demonstration.getDueAt()));
        assertThat(transactions.get()).isEqualTo(1);
    }

    @Test
    void start_writesTheFixedInstructionsOfTheModalityWithTheSkillsOfThePath() {
        learningPath.addPath(7, STUDENT, true, "rest-apis", "sql");
        profiles.save(new VerifierProfile(10, "sql"));

        FinalDemonstration project = start().value();
        FinalDemonstration exam = service.handle(new StartFinalDemonstrationCommand(STUDENT, 7,
                DemonstrationModality.SUPERVISED_EXAM)).value();

        assertThat(project.getInstructions()).contains("java, sql").contains("3 days").contains("70");
        assertThat(exam.getInstructions()).contains("rest apis, sql").contains("24 hours").contains("70");
        assertThat(exam.getDueAt()).isEqualTo(exam.getStartedAt().plus(Duration.ofHours(24)));
    }

    @Test
    void start_ofAPathWithManySkills_cutsTheSkillListSoTheInstructionsFit() {
        String[] skills = new String[120];
        for (int i = 0; i < skills.length; i++) {
            skills[i] = "advanced-distributed-systems-topic-" + i;
        }
        skills[0] = "java";
        learningPath.addPath(8, STUDENT, true, skills);

        Result<FinalDemonstration> result = service.handle(new StartFinalDemonstrationCommand(STUDENT, 8,
                DemonstrationModality.ADVANCED_PROJECT));

        assertThat(result.isSuccess()).as(String.valueOf(result.error())).isTrue();
        String instructions = result.value().getInstructions();
        assertThat(instructions).hasSizeLessThanOrEqualTo(FinalDemonstration.MAX_INSTRUCTIONS_LENGTH)
                .startsWith("Build a project").contains("java, advanced distributed systems topic 1")
                .contains("…").contains("3 days").contains("70");
    }

    @Test
    void start_writesTheInstructionsInTheLanguageOfTheRequest() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("es-419"));

        FinalDemonstration demonstration = start().value();

        assertThat(demonstration.getInstructions()).startsWith("Construye").contains("java, sql")
                .contains("3 días");
    }

    @Test
    void start_ofAPathThatIsNotCompleted_isRejected() {
        learningPath.addPath(6, STUDENT, false, "java");

        Result<FinalDemonstration> result = service.handle(new StartFinalDemonstrationCommand(STUDENT, 6,
                DemonstrationModality.SUPERVISED_EXAM));

        assertFailure(result, AssessmentPeerReviewError.PATH_NOT_COMPLETED);
        assertThat(demonstrations.demonstrations()).isEmpty();
        assertThat(events.published()).isEmpty();
    }

    @Test
    void start_ofAnUnknownPath_isRejected() {
        assertFailure(service.handle(new StartFinalDemonstrationCommand(STUDENT, 99,
                DemonstrationModality.SUPERVISED_EXAM)), AssessmentPeerReviewError.LEARNING_PATH_NOT_FOUND);
    }

    @Test
    void start_ofAnotherStudentsPath_isRejected() {
        assertFailure(service.handle(new StartFinalDemonstrationCommand(2, PATH,
                DemonstrationModality.SUPERVISED_EXAM)), AssessmentPeerReviewError.NOT_PATH_OWNER);
    }

    @Test
    void start_withoutModality_isRejected() {
        assertFailure(service.handle(new StartFinalDemonstrationCommand(STUDENT, PATH, null)),
                AssessmentPeerReviewError.INVALID_MODALITY);
        assertThat(demonstrations.demonstrations()).isEmpty();
    }

    @Test
    void start_withoutAnAvailableVerifier_isRejectedAndSavesNothing() {
        profiles.profiles().get(0).setAvailability(false);

        assertFailure(start(), AssessmentPeerReviewError.NO_VERIFIER_AVAILABLE);
        assertThat(demonstrations.demonstrations()).isEmpty();
        assertThat(events.published()).isEmpty();
    }

    @Test
    void start_whenThePathAlreadyHasOne_isRejected() {
        start();

        assertFailure(start(), AssessmentPeerReviewError.DEMONSTRATION_ALREADY_ACTIVE);
        assertThat(demonstrations.demonstrations()).hasSize(1);
    }

    @Test
    void start_afterACancellation_isAllowed() {
        FinalDemonstration first = start().value();
        service.handle(new CancelFinalDemonstrationCommand(first.getId(), STUDENT));

        assertThat(start().isSuccess()).isTrue();
        assertThat(demonstrations.demonstrations()).hasSize(2);
    }

    @Test
    void start_whenThePreviousOneIsOverdue_expiresItAndStartsANewOne() {
        FinalDemonstration previous = overdue();

        Result<FinalDemonstration> result = start();

        assertThat(result.isSuccess()).isTrue();
        assertThat(previous.getStatus()).isEqualTo(DemonstrationStatus.EXPIRED);
        assertThat(demonstrations.lockedDemonstrations()).containsExactly(previous.getId());
        assertThat(demonstrations.demonstrations()).hasSize(2);
        assertThat(result.value().getStatus()).isEqualTo(DemonstrationStatus.SCHEDULED);
    }

    @Test
    void start_afterAnExpiredOne_isAllowed() {
        FinalDemonstration previous = overdue();
        service.handle(new ExpireFinalDemonstrationCommand(previous.getId()));

        assertThat(start().isSuccess()).isTrue();
        assertThat(demonstrations.demonstrations()).hasSize(2);
    }

    @Test
    void start_whenTwoRequestsRace_theLoserHearsItIsAlreadyActive() {
        // The other request saves its demonstration after the check of this one, so the unique index rejects the save.
        FakeFinalDemonstrationRepository racing = new FakeFinalDemonstrationRepository() {
            @Override
            public FinalDemonstration save(FinalDemonstration demonstration) {
                super.save(new FinalDemonstration(STUDENT, PATH, "java", VERIFIER,
                        DemonstrationModality.SUPERVISED_EXAM, Instant.now(), "Solve it."));
                throw new DataIntegrityViolationException("uq_final_demonstrations_active_path");
            }
        };
        FinalDemonstrationCommandServiceImpl racingService = new FinalDemonstrationCommandServiceImpl(racing,
                learningPath, new DemonstrationAssignmentServiceImpl(profiles, cases, racing,
                new DefaultVerifierMatcher()), events, TransactionOperations.withoutTransaction(),
                TestMessages.source());

        Result<FinalDemonstration> result = racingService.handle(new StartFinalDemonstrationCommand(STUDENT, PATH,
                DemonstrationModality.ADVANCED_PROJECT));

        assertFailure(result, AssessmentPeerReviewError.DEMONSTRATION_ALREADY_ACTIVE);
        assertThat(events.published()).isEmpty();
    }

    @Test
    void start_whenTheDatabaseFails_returnsADatabaseError() {
        demonstrations.failOnSave(new org.springframework.dao.DataAccessResourceFailureException("down"));

        assertFailure(start(), AssessmentPeerReviewError.DATABASE_ERROR);
        assertThat(events.published()).isEmpty();
    }

    @Test
    void start_picksTheVerifierWithTheFewestActiveDemonstrations() {
        profiles.save(new VerifierProfile(10, "sql"));
        demonstrations.save(new FinalDemonstration(2, 20, "java", VERIFIER, DemonstrationModality.SUPERVISED_EXAM,
                Instant.now(), "Solve it."));

        FinalDemonstration chosen = start().value();

        assertThat(chosen.getVerifierUserId()).isEqualTo(10);
        assertThat(chosen.getSkillTag()).isEqualTo("sql");
    }

    // ---------- Expire (R5) ----------

    @Test
    void expire_ofAnOverdueDemonstration_marksItExpired() {
        FinalDemonstration demonstration = overdue();

        Result<FinalDemonstration> result = service.handle(new ExpireFinalDemonstrationCommand(demonstration.getId()));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.value().getStatus()).isEqualTo(DemonstrationStatus.EXPIRED);
        assertThat(demonstrations.lockedDemonstrations()).containsExactly(demonstration.getId());
    }

    @Test
    void expire_ofADemonstrationStillOnTime_isRejectedAndChangesNothing() {
        FinalDemonstration demonstration = start().value();

        assertFailure(service.handle(new ExpireFinalDemonstrationCommand(demonstration.getId())),
                AssessmentPeerReviewError.DEMONSTRATION_NOT_SCHEDULED);
        assertThat(demonstration.getStatus()).isEqualTo(DemonstrationStatus.SCHEDULED);
        assertFailure(service.handle(new ExpireFinalDemonstrationCommand(99)),
                AssessmentPeerReviewError.DEMONSTRATION_NOT_FOUND);
    }

    // ---------- Cancel ----------

    @Test
    void cancel_cancelsTheDemonstrationAndPublishesTheEvent() {
        FinalDemonstration demonstration = start().value();
        events.published().clear();

        Result<FinalDemonstration> result = service.handle(
                new CancelFinalDemonstrationCommand(demonstration.getId(), STUDENT));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.value().getStatus()).isEqualTo(DemonstrationStatus.CANCELLED);
        assertThat(events.published()).containsExactly(
                new FinalDemonstrationCancelled(demonstration.getId(), STUDENT, VERIFIER));
    }

    @Test
    void cancel_twice_orOfAnotherStudent_isRejected() {
        FinalDemonstration demonstration = start().value();

        assertFailure(service.handle(new CancelFinalDemonstrationCommand(demonstration.getId(), 2)),
                AssessmentPeerReviewError.NOT_DEMONSTRATION_OWNER);

        service.handle(new CancelFinalDemonstrationCommand(demonstration.getId(), STUDENT));
        events.published().clear();

        assertFailure(service.handle(new CancelFinalDemonstrationCommand(demonstration.getId(), STUDENT)),
                AssessmentPeerReviewError.DEMONSTRATION_NOT_SCHEDULED);
        assertThat(events.published()).isEmpty();
    }

    @Test
    void cancel_afterTheDeadline_expiresItInstead() {
        FinalDemonstration demonstration = overdue();

        assertFailure(service.handle(new CancelFinalDemonstrationCommand(demonstration.getId(), STUDENT)),
                AssessmentPeerReviewError.DEMONSTRATION_DEADLINE_PASSED);
        assertThat(demonstration.getStatus()).isEqualTo(DemonstrationStatus.EXPIRED);
        assertThat(events.published()).isEmpty();
    }

    @Test
    void cancel_ofAnUnknownDemonstration_isRejected() {
        assertFailure(service.handle(new CancelFinalDemonstrationCommand(99, STUDENT)),
                AssessmentPeerReviewError.DEMONSTRATION_NOT_FOUND);
    }
}
