package com.innovify.skillswap.reputation.application.eventhandlers;

import com.innovify.skillswap.moderationdisputes.domain.model.events.VerifierSanctioned;
import com.innovify.skillswap.reputation.application.commandservices.ReputationCommandService;
import com.innovify.skillswap.reputation.domain.model.commands.ApplySanctionCommand;
import com.innovify.skillswap.shared.domain.events.DomainEventHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A Verificador senior sanctioned a verifier after the report of a student (R3): the sanction is recorded in their
 * reliability, which drops 25 points. Moderation &amp; Disputes publishes it once, when the report is resolved.
 */
public class ApplySanctionEventHandler implements DomainEventHandler<VerifierSanctioned> {

    private static final Logger log = LoggerFactory.getLogger(ApplySanctionEventHandler.class);

    private final ReputationCommandService commandService;

    public ApplySanctionEventHandler(ReputationCommandService commandService) {
        this.commandService = commandService;
    }

    @Override
    public void handle(VerifierSanctioned event) {
        var result = commandService.handle(new ApplySanctionCommand(event.verifierUserId()));
        if (result.isFailure()) {
            log.warn("The sanction of the dispute {} was not recorded in the reputation: {}", event.disputeId(),
                    result.error());
        }
    }
}
