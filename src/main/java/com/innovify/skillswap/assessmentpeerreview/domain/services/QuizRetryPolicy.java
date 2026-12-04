package com.innovify.skillswap.assessmentpeerreview.domain.services;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Domain service (R7): attempts are unlimited, but after a failed attempt on a node the student waits before the next
 * one. The wait depends on the plan (see {@code PlanLimitsView#quizRetryWait()}).
 */
public final class QuizRetryPolicy {

    private QuizRetryPolicy() {
    }

    /**
     * When the student can try the node again.
     *
     * @param lastFailedAt when the last failed attempt on the node was completed; null when there is none
     * @param wait         the wait of the plan of the student
     * @param now          the current moment
     * @return the moment of the next attempt while it is still in the future; empty when they can try now
     */
    public static Optional<Instant> retryAt(Instant lastFailedAt, Duration wait, Instant now) {
        Objects.requireNonNull(now, "now");
        if (lastFailedAt == null || wait == null) {
            return Optional.empty();
        }
        Instant retryAt = lastFailedAt.plus(wait);
        return now.isBefore(retryAt) ? Optional.of(retryAt) : Optional.empty();
    }
}
