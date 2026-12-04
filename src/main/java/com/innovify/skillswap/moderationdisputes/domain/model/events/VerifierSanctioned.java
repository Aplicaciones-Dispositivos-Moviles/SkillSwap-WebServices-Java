package com.innovify.skillswap.moderationdisputes.domain.model.events;

import com.innovify.skillswap.shared.domain.events.DomainEvent;

/**
 * A Verificador senior upheld the report of a student against a verifier and sanctioned them. Reputation applies the
 * sanction to their reliability.
 *
 * @param disputeId      the report
 * @param verifierUserId the sanctioned verifier
 */
public record VerifierSanctioned(int disputeId, int verifierUserId) implements DomainEvent {
}
