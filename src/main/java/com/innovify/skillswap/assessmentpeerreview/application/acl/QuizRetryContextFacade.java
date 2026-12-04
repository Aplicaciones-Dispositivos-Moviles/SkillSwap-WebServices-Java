package com.innovify.skillswap.assessmentpeerreview.application.acl;

import java.time.Instant;
import java.util.Optional;

/**
 * Anti-corruption facade through which other bounded contexts (Learning Path Engine) ask whether a student is still
 * waiting after a failed attempt on a node (R7), without depending on the attempts.
 */
public interface QuizRetryContextFacade {

    /**
     * When the student can try the assessment of the node again: 24 h after their last failed attempt on the free
     * plan, 4 h on the monthly plan. Empty when they can try now.
     */
    Optional<Instant> retryAt(int studentId, int pathNodeId);
}
