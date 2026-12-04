package com.innovify.skillswap.assessmentpeerreview.infrastructure.scheduling;

import com.innovify.skillswap.assessmentpeerreview.application.commandservices.FinalDemonstrationCommandService;
import com.innovify.skillswap.assessmentpeerreview.domain.model.AssessmentPeerReviewError;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.FinalDemonstration;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.ExpireFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.FinalDemonstrationRepository;
import com.innovify.skillswap.shared.application.Result;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * R5: looks periodically, with the same interval as the review deadlines, for the final demonstrations whose deadline
 * passed without a video and stores them as expired, so the student can start another one. Each demonstration is
 * locked while it is handled and one already handled is left as is, so running it again, or on several instances, is
 * safe. Reads also show such a demonstration as expired before this runs.
 */
@Component
@ConditionalOnProperty(name = "final-demonstrations.expiry-enabled", havingValue = "true", matchIfMissing = true)
public class FinalDemonstrationExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(FinalDemonstrationExpiryScheduler.class);

    private final FinalDemonstrationRepository demonstrationRepository;
    private final FinalDemonstrationCommandService commandService;

    public FinalDemonstrationExpiryScheduler(FinalDemonstrationRepository demonstrationRepository,
                                             FinalDemonstrationCommandService commandService) {
        this.demonstrationRepository = demonstrationRepository;
        this.commandService = commandService;
    }

    @Scheduled(initialDelayString = "${review-deadlines.check-interval:15m}",
            fixedDelayString = "${review-deadlines.check-interval:15m}")
    public void expireOverdueDemonstrations() {
        int failed = expireOverdue();
        if (failed > 0) {
            log.warn("{} overdue final demonstrations could not be expired; they are retried later", failed);
        }
    }

    /**
     * Expires every overdue demonstration and answers how many could not be expired. One that is no longer waiting
     * for its video when it is locked (the video arrived, or a read already expired it) is the normal race, not a
     * failure.
     */
    int expireOverdue() {
        int failed = 0;
        for (Integer demonstrationId : demonstrationRepository.findOverdueIds(Instant.now())) {
            Result<FinalDemonstration> result = commandService.handle(
                    new ExpireFinalDemonstrationCommand(demonstrationId));
            if (result.isFailure() && result.error() != AssessmentPeerReviewError.DEMONSTRATION_NOT_SCHEDULED) {
                failed++;
            }
        }
        return failed;
    }
}
