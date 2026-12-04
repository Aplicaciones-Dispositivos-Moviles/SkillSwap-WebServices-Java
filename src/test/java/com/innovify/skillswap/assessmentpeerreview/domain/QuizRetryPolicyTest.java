package com.innovify.skillswap.assessmentpeerreview.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.innovify.skillswap.assessmentpeerreview.domain.services.QuizRetryPolicy;
import com.innovify.skillswap.subscriptionbilling.application.acl.PlanLimitsView;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class QuizRetryPolicyTest {

    private static final Instant FAILED_AT = Instant.parse("2026-12-04T10:00:00Z");

    @Test
    void withinTheWait_answersWhenTheStudentCanTryAgain() {
        assertThat(QuizRetryPolicy.retryAt(FAILED_AT, Duration.ofHours(24), FAILED_AT.plusSeconds(3600)))
                .contains(Instant.parse("2026-12-05T10:00:00Z"));
    }

    @Test
    void afterTheWaitOrWithoutAFailure_answersEmpty() {
        assertThat(QuizRetryPolicy.retryAt(FAILED_AT, Duration.ofHours(4), FAILED_AT.plus(Duration.ofHours(4))))
                .isEmpty();
        assertThat(QuizRetryPolicy.retryAt(null, Duration.ofHours(4), FAILED_AT)).isEmpty();
    }

    @Test
    void theWaitIs24HoursOnTheFreePlanAnd4HoursOnTheMonthlyPlan() {
        assertThat(new PlanLimitsView("Free", 1, 1, 3, null, 5).quizRetryWait()).isEqualTo(Duration.ofHours(24));
        assertThat(new PlanLimitsView("Premium", 3, null, 15, 48, null).quizRetryWait())
                .isEqualTo(Duration.ofHours(4));
    }
}
