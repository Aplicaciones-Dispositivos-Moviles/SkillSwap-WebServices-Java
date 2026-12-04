package com.innovify.skillswap.assessmentpeerreview.domain.model.events;

import com.innovify.skillswap.shared.domain.events.DomainEvent;
import java.time.Instant;

/**
 * A student started the final demonstration of a completed path and a verifier was assigned (US28, R5).
 *
 * @param demonstrationId the demonstration
 * @param studentId       the student
 * @param verifierUserId  the assigned verifier
 * @param skillTag        the skill the verifier is enabled in
 * @param startedAt       when it started
 * @param dueAt           until when the video is accepted
 */
public record FinalDemonstrationStarted(int demonstrationId, int studentId, int verifierUserId, String skillTag,
                                        Instant startedAt, Instant dueAt) implements DomainEvent {
}
