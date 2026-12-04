package com.innovify.skillswap.assessmentpeerreview.application.acl;

import com.innovify.skillswap.assessmentpeerreview.domain.repositories.AssessmentAttemptRepository;
import com.innovify.skillswap.assessmentpeerreview.domain.services.QuizRetryPolicy;
import com.innovify.skillswap.subscriptionbilling.application.acl.SubscriptionContextFacade;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Facade implementation over the attempts and the plan of the student. */
@Service
public class QuizRetryContextFacadeImpl implements QuizRetryContextFacade {

    private final AssessmentAttemptRepository attemptRepository;
    private final SubscriptionContextFacade subscriptionFacade;

    public QuizRetryContextFacadeImpl(AssessmentAttemptRepository attemptRepository,
                                      SubscriptionContextFacade subscriptionFacade) {
        this.attemptRepository = attemptRepository;
        this.subscriptionFacade = subscriptionFacade;
    }

    @Override
    public Optional<Instant> retryAt(int studentId, int pathNodeId) {
        Optional<Instant> lastFailedAt = attemptRepository.findLatestFailedAt(studentId, pathNodeId);
        if (lastFailedAt.isEmpty()) {
            return Optional.empty();
        }
        return QuizRetryPolicy.retryAt(lastFailedAt.get(),
                subscriptionFacade.getPlanLimits(studentId).quizRetryWait(), Instant.now());
    }
}
