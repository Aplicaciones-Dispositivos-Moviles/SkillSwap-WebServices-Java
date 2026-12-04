package com.innovify.skillswap.assessmentpeerreview.domain.model.events;

import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.CaseType;
import com.innovify.skillswap.shared.domain.events.DomainEvent;
import java.time.Instant;

/**
 * A verification case was given to a verifier and stored: when it is opened, appealed, reopened for a reevaluation,
 * taken back from a suspended verifier, waiting for a verifier of its skill, or reassigned after a missed deadline.
 * The verifier is told with a push notification.
 *
 * @param caseId         the case, the id the verifier app opens
 * @param verifierUserId the verifier who has to review it now
 * @param skillTag       the skill of the case
 * @param caseType       a quiz or a mini-project
 * @param reviewDueAt    when the review is due; null for the cases without a deadline
 */
public record VerificationCaseAssigned(int caseId, int verifierUserId, String skillTag, CaseType caseType,
                                       Instant reviewDueAt) implements DomainEvent {
}
