package com.innovify.skillswap.subscriptionbilling.application.acl;

import java.time.Duration;

/**
 * The limits of the plan a student is on right now, as other bounded contexts consume them. Exactly one of the two
 * review deadlines is set.
 *
 * @param plan                       Free or Premium
 * @param maxActiveRoutes            learning paths that can be active at the same time
 * @param maxTotalRoutes             learning paths in total, whatever their state; null means no cap
 * @param monthlyEscalations         verification cases the student can open in a calendar month
 * @param reviewDeadlineHours        hours a verifier has to review a case, or null
 * @param reviewDeadlineBusinessDays business days (Monday to Friday) a verifier has to review a case, or null
 */
public record PlanLimitsView(String plan, int maxActiveRoutes, Integer maxTotalRoutes, int monthlyEscalations,
                             Integer reviewDeadlineHours, Integer reviewDeadlineBusinessDays) {

    /** How long a student on the free plan waits after a failed quiz before trying the node again (R7). */
    public static final Duration FREE_QUIZ_RETRY_WAIT = Duration.ofHours(24);
    /** How long a student on the monthly (Premium) plan waits after a failed quiz before trying again (R7). */
    public static final Duration PREMIUM_QUIZ_RETRY_WAIT = Duration.ofHours(4);

    public boolean isFree() {
        return "Free".equals(plan);
    }

    /** The wait after a failed quiz attempt before the next attempt on the same node: 24 h free, 4 h monthly. */
    public Duration quizRetryWait() {
        return isFree() ? FREE_QUIZ_RETRY_WAIT : PREMIUM_QUIZ_RETRY_WAIT;
    }
}
