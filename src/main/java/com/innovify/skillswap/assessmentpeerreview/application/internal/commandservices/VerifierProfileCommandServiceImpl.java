package com.innovify.skillswap.assessmentpeerreview.application.internal.commandservices;

import com.innovify.skillswap.assessmentpeerreview.application.commandservices.VerifierProfileCommandService;
import com.innovify.skillswap.assessmentpeerreview.application.internal.CaseAssignmentService;
import com.innovify.skillswap.assessmentpeerreview.domain.model.AssessmentPeerReviewError;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.UpdateVerifierAvailabilityCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerifierProfileRepository;
import com.innovify.skillswap.shared.application.Result;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Verifier profile command service. Not {@code @Transactional}: saving the profile and giving it the pending
 * cases it can take is one unit, run in the given {@link TransactionOperations}. The profile is created by
 * VerifierEnablementService when the final demonstration of the student is approved.
 */
@Service
public class VerifierProfileCommandServiceImpl implements VerifierProfileCommandService {

    private static final Logger log = LoggerFactory.getLogger(VerifierProfileCommandServiceImpl.class);

    private final VerifierProfileRepository profileRepository;
    private final CaseAssignmentService caseAssignmentService;
    private final TransactionOperations transactions;
    private final AssessmentPeerReviewFailures failures;

    public VerifierProfileCommandServiceImpl(VerifierProfileRepository profileRepository,
                                             CaseAssignmentService caseAssignmentService,
                                             TransactionOperations transactions,
                                             MessageSource messageSource) {
        this.profileRepository = profileRepository;
        this.caseAssignmentService = caseAssignmentService;
        this.transactions = transactions;
        this.failures = new AssessmentPeerReviewFailures(messageSource);
    }

    @Override
    public Result<VerifierProfile> handle(UpdateVerifierAvailabilityCommand command) {
        try {
            Optional<VerifierProfile> found = profileRepository.findByUserId(command.userId());
            if (found.isEmpty() || !found.get().isVerified()) {
                return failures.failure(AssessmentPeerReviewError.NOT_A_VERIFIER);
            }
            VerifierProfile profile = found.get().setAvailability(command.available());

            VerifierProfile saved = transactions.execute(status -> {
                VerifierProfile stored = profileRepository.save(profile);

                // Turning availability on puts the verifier back in the queue; cases already assigned stay.
                if (command.available()) {
                    caseAssignmentService.assignPending(stored.getSkillTags());
                }
                return stored;
            });

            return Result.success(saved);
        } catch (RuntimeException exception) {
            log.error("Could not update the availability of user {}", command.userId(), exception);
            return failures.failure(AssessmentPeerReviewFailures.toError(exception));
        }
    }
}
