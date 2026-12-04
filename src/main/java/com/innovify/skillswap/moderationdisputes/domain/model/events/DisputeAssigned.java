package com.innovify.skillswap.moderationdisputes.domain.model.events;

import com.innovify.skillswap.moderationdisputes.domain.model.valueobjects.DisputeSourceType;
import com.innovify.skillswap.shared.domain.events.DomainEvent;

/**
 * A dispute was given to its reviewer and stored: when it is opened (a suspicious certificate is escalated) or when a
 * reviewer becomes available for a dispute that was waiting. The reviewer is told with a push notification.
 *
 * @param disputeId      the dispute, the id the verifier app opens (also for a certificate review)
 * @param reviewerUserId the senior verifier, or the fallback verifier, who has to resolve it
 * @param sourceType     where the dispute comes from; a certificate review is announced as such
 */
public record DisputeAssigned(int disputeId, int reviewerUserId, DisputeSourceType sourceType)
        implements DomainEvent {
}
