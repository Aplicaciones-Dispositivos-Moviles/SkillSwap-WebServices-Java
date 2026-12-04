package com.innovify.skillswap.assessmentpeerreview.application.internal.commandservices;

import com.innovify.skillswap.assessmentpeerreview.application.commandservices.FinalDemonstrationCommandService;
import com.innovify.skillswap.assessmentpeerreview.application.internal.DemonstrationAssignment;
import com.innovify.skillswap.assessmentpeerreview.application.internal.DemonstrationAssignmentService;
import com.innovify.skillswap.assessmentpeerreview.domain.model.AssessmentPeerReviewError;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.FinalDemonstration;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.CancelFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.ExpireFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.StartFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.events.FinalDemonstrationCancelled;
import com.innovify.skillswap.assessmentpeerreview.domain.model.events.FinalDemonstrationStarted;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.DemonstrationModality;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.FinalDemonstrationRepository;
import com.innovify.skillswap.learningpathengine.application.acl.LearningPathContextFacade;
import com.innovify.skillswap.learningpathengine.application.acl.PathCompletionView;
import com.innovify.skillswap.shared.application.Result;
import com.innovify.skillswap.shared.domain.events.DomainEventPublisher;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Final demonstration command service. Like the other command services it is not {@code @Transactional}: the
 * checks run first and the writes go in one explicit transaction.
 *
 * <p>The path must be completed and belong to the student and cannot have another demonstration that still counts;
 * one whose deadline passed without a video is expired on the way. The demonstration starts now, is due after the
 * time limit of the modality and carries the fixed instructions of the modality, written in the language of the
 * request with the skills of the path. The verifier is chosen among the available ones enabled in a skill of the
 * path, with the least work. Changing a demonstration reads it with a lock inside the transaction.
 */
@Service
public class FinalDemonstrationCommandServiceImpl implements FinalDemonstrationCommandService {

    private static final Logger log = LoggerFactory.getLogger(FinalDemonstrationCommandServiceImpl.class);

    private final FinalDemonstrationRepository demonstrationRepository;
    private final LearningPathContextFacade learningPathFacade;
    private final DemonstrationAssignmentService assignmentService;
    private final DomainEventPublisher eventPublisher;
    private final TransactionOperations transactions;
    private final MessageSource messageSource;
    private final AssessmentPeerReviewFailures failures;

    public FinalDemonstrationCommandServiceImpl(FinalDemonstrationRepository demonstrationRepository,
                                                LearningPathContextFacade learningPathFacade,
                                                DemonstrationAssignmentService assignmentService,
                                                DomainEventPublisher eventPublisher,
                                                TransactionOperations transactions,
                                                MessageSource messageSource) {
        this.demonstrationRepository = demonstrationRepository;
        this.learningPathFacade = learningPathFacade;
        this.assignmentService = assignmentService;
        this.eventPublisher = eventPublisher;
        this.transactions = transactions;
        this.messageSource = messageSource;
        this.failures = new AssessmentPeerReviewFailures(messageSource);
    }

    @Override
    public Result<FinalDemonstration> handle(StartFinalDemonstrationCommand command) {
        try {
            Optional<PathCompletionView> found = learningPathFacade.getPathCompletion(command.learningPathId());
            if (found.isEmpty()) {
                return failures.failure(AssessmentPeerReviewError.LEARNING_PATH_NOT_FOUND);
            }
            PathCompletionView path = found.get();
            if (path.studentId() != command.studentId()) {
                return failures.failure(AssessmentPeerReviewError.NOT_PATH_OWNER);
            }
            if (command.modality() == null) {
                return failures.failure(AssessmentPeerReviewError.INVALID_MODALITY);
            }
            if (!path.completed()) {
                return failures.failure(AssessmentPeerReviewError.PATH_NOT_COMPLETED);
            }
            Instant now = Instant.now();
            Optional<FinalDemonstration> blocking = demonstrationRepository.findBlockingByLearningPathId(path.pathId());
            if (blocking.isPresent() && !blocking.get().isOverdue(now)) {
                return failures.failure(AssessmentPeerReviewError.DEMONSTRATION_ALREADY_ACTIVE);
            }

            Optional<DemonstrationAssignment> assignment = assignmentService.findVerifier(command.studentId(),
                    path.skillTags());
            if (assignment.isEmpty()) {
                return failures.failure(AssessmentPeerReviewError.NO_VERIFIER_AVAILABLE);
            }

            FinalDemonstration demonstration = new FinalDemonstration(command.studentId(), path.pathId(),
                    assignment.get().skillTag(), assignment.get().verifierUserId(), command.modality(), now,
                    instructions(command.modality(), path.skillTags()));
            Integer overdueId = blocking.map(FinalDemonstration::getId).orElse(null);
            Result<FinalDemonstration> result;
            try {
                result = transactions.execute(status -> {
                    // The previous demonstration ran out of time without a video: it expires so this one can start.
                    if (overdueId != null) {
                        Optional<FinalDemonstration> previous = demonstrationRepository.findByIdForUpdate(overdueId);
                        if (previous.isPresent() && previous.get().isOverdue(Instant.now())) {
                            demonstrationRepository.save(previous.get().expire(Instant.now()));
                        }
                    }
                    return Result.success(demonstrationRepository.save(demonstration));
                });
            } catch (DataIntegrityViolationException exception) {
                // Two requests at once, or the previous one got its video meanwhile: the unique index lets only one
                // demonstration per path through.
                if (demonstrationRepository.findBlockingByLearningPathId(path.pathId()).isPresent()) {
                    return failures.failure(AssessmentPeerReviewError.DEMONSTRATION_ALREADY_ACTIVE);
                }
                throw exception;
            }

            FinalDemonstration saved = result.value();
            eventPublisher.publish(new FinalDemonstrationStarted(saved.getId(), saved.getStudentId(),
                    saved.getVerifierUserId(), saved.getSkillTag(), saved.getStartedAt(), saved.getDueAt()));
            return result;
        } catch (RuntimeException exception) {
            log.error("The final demonstration of the path {} could not be started", command.learningPathId(),
                    exception);
            return failures.failure(AssessmentPeerReviewFailures.toError(exception));
        }
    }

    @Override
    public Result<FinalDemonstration> handle(CancelFinalDemonstrationCommand command) {
        try {
            if (demonstrationRepository.findById(command.demonstrationId()).isEmpty()) {
                return failures.failure(AssessmentPeerReviewError.DEMONSTRATION_NOT_FOUND);
            }

            Result<FinalDemonstration> result = transactions.execute(status -> {
                // Read again under the lock: it may have been cancelled or received its video meanwhile.
                Optional<FinalDemonstration> locked = demonstrationRepository.findByIdForUpdate(
                        command.demonstrationId());
                if (locked.isEmpty()) {
                    return failures.<FinalDemonstration>failure(AssessmentPeerReviewError.DEMONSTRATION_NOT_FOUND);
                }
                FinalDemonstration demonstration = locked.get();
                if (!demonstration.isOwnedBy(command.studentId())) {
                    return failures.<FinalDemonstration>failure(AssessmentPeerReviewError.NOT_DEMONSTRATION_OWNER);
                }
                if (demonstration.isOverdue(Instant.now())) {
                    // Nothing to cancel any more: the deadline passed, so it is stored as expired.
                    demonstrationRepository.save(demonstration.expire(Instant.now()));
                    return failures.<FinalDemonstration>failure(
                            AssessmentPeerReviewError.DEMONSTRATION_DEADLINE_PASSED);
                }
                if (!demonstration.isScheduled()) {
                    return failures.<FinalDemonstration>failure(AssessmentPeerReviewError.DEMONSTRATION_NOT_SCHEDULED);
                }
                return Result.success(demonstrationRepository.save(demonstration.cancel()));
            });

            if (result.isSuccess()) {
                FinalDemonstration saved = result.value();
                eventPublisher.publish(new FinalDemonstrationCancelled(saved.getId(), saved.getStudentId(),
                        saved.getVerifierUserId()));
            }
            return result;
        } catch (RuntimeException exception) {
            log.error("The final demonstration {} could not be cancelled", command.demonstrationId(), exception);
            return failures.failure(AssessmentPeerReviewFailures.toError(exception));
        }
    }

    @Override
    public Result<FinalDemonstration> handle(ExpireFinalDemonstrationCommand command) {
        try {
            return transactions.execute(status -> change(command.demonstrationId(), demonstration -> {
                if (!demonstration.isOverdue(Instant.now())) {
                    return failures.failure(AssessmentPeerReviewError.DEMONSTRATION_NOT_SCHEDULED);
                }
                return Result.success(demonstrationRepository.save(demonstration.expire(Instant.now())));
            }));
        } catch (RuntimeException exception) {
            log.error("The final demonstration {} could not be expired", command.demonstrationId(), exception);
            return failures.failure(AssessmentPeerReviewFailures.toError(exception));
        }
    }

    /** Reads the demonstration with a lock (inside the current transaction) and applies the change to it. */
    private Result<FinalDemonstration> change(int demonstrationId,
                                              Function<FinalDemonstration, Result<FinalDemonstration>> change) {
        Optional<FinalDemonstration> locked = demonstrationRepository.findByIdForUpdate(demonstrationId);
        if (locked.isEmpty()) {
            return failures.failure(AssessmentPeerReviewError.DEMONSTRATION_NOT_FOUND);
        }
        return change.apply(locked.get());
    }

    /**
     * The fixed statement of the modality with the skills of the path, in the language of the request (no AI). A path
     * with so many skills that the statement would not fit in {@value FinalDemonstration#MAX_INSTRUCTIONS_LENGTH}
     * characters lists the first ones and ends the list with an ellipsis.
     */
    private String instructions(DemonstrationModality modality, List<String> skillTags) {
        String code = "FinalDemonstrationInstructions" + modality.value();
        String withoutSkills = messageSource.getMessage(code, new Object[]{""}, LocaleContextHolder.getLocale());
        int room = FinalDemonstration.MAX_INSTRUCTIONS_LENGTH - withoutSkills.strip().length();

        String skills = String.join(", ", skillTags.stream().map(tag -> tag.replace('-', ' ')).toList());
        if (skills.length() > room) {
            String cut = skills.substring(0, Math.max(0, room - 1));
            int lastSeparator = cut.lastIndexOf(", ");
            skills = (lastSeparator > 0 ? cut.substring(0, lastSeparator) : cut) + "\u2026";
        }
        return messageSource.getMessage(code, new Object[]{skills}, LocaleContextHolder.getLocale());
    }
}
