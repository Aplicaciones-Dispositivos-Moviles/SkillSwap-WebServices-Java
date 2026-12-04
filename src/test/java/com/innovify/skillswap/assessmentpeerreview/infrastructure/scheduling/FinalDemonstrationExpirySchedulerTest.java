package com.innovify.skillswap.assessmentpeerreview.infrastructure.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import com.innovify.skillswap.assessmentpeerreview.application.commandservices.FinalDemonstrationCommandService;
import com.innovify.skillswap.assessmentpeerreview.application.fakes.FakeFinalDemonstrationRepository;
import com.innovify.skillswap.assessmentpeerreview.domain.model.AssessmentPeerReviewError;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.FinalDemonstration;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.CancelFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.ExpireFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.StartFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.DemonstrationModality;
import com.innovify.skillswap.shared.application.Result;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Demonstrations 1, 2 and 3 are overdue; the command service answers what each test sets for each of them. */
class FinalDemonstrationExpirySchedulerTest {

    private final FakeFinalDemonstrationRepository demonstrations = new FakeFinalDemonstrationRepository();
    private final Map<Integer, Result<FinalDemonstration>> answers = new HashMap<>();
    private final List<Integer> expired = new ArrayList<>();
    private FinalDemonstrationExpiryScheduler scheduler;

    @BeforeEach
    void setUp() {
        for (int student = 1; student <= 3; student++) {
            demonstrations.save(new FinalDemonstration(student, 10 + student, "java", 9,
                    DemonstrationModality.SUPERVISED_EXAM, Instant.now().minus(Duration.ofHours(25)), "Solve it."));
        }
        FinalDemonstrationCommandService commands = new FinalDemonstrationCommandService() {
            @Override
            public Result<FinalDemonstration> handle(StartFinalDemonstrationCommand command) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Result<FinalDemonstration> handle(CancelFinalDemonstrationCommand command) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Result<FinalDemonstration> handle(ExpireFinalDemonstrationCommand command) {
                expired.add(command.demonstrationId());
                return answers.getOrDefault(command.demonstrationId(), Result.success(null));
            }
        };
        scheduler = new FinalDemonstrationExpiryScheduler(demonstrations, commands);
    }

    private static Result<FinalDemonstration> failure(AssessmentPeerReviewError error) {
        return Result.failure(error, error.name());
    }

    @Test
    void expire_triesEveryOverdueDemonstrationAndCountsTheRealFailures() {
        answers.put(2, failure(AssessmentPeerReviewError.DATABASE_ERROR));

        int failed = scheduler.expireOverdue();

        assertThat(expired).containsExactlyInAnyOrder(1, 2, 3);
        assertThat(failed).isEqualTo(1);
    }

    @Test
    void expire_ofADemonstrationThatGotItsVideoOrExpiredMeanwhile_isNotAFailure() {
        // The normal race: between the lookup and the lock the student uploaded the video, or a read expired it.
        answers.put(1, failure(AssessmentPeerReviewError.DEMONSTRATION_NOT_SCHEDULED));
        answers.put(3, failure(AssessmentPeerReviewError.DEMONSTRATION_NOT_SCHEDULED));

        int failed = scheduler.expireOverdue();

        assertThat(expired).containsExactlyInAnyOrder(1, 2, 3);
        assertThat(failed).isZero();
    }
}
