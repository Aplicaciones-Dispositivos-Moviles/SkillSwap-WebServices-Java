package com.innovify.skillswap.assessmentpeerreview.application.commandservices;

import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.UpdateVerifierAvailabilityCommand;
import com.innovify.skillswap.shared.application.Result;

/**
 * Verifier profile command service interface. The profile itself is created when the final demonstration of the
 * student is approved (see VerifierEnablementService), never on request.
 */
public interface VerifierProfileCommandService {

    /** Switches the availability of the verifier; turning it on puts them back in the queue. */
    Result<VerifierProfile> handle(UpdateVerifierAvailabilityCommand command);
}
