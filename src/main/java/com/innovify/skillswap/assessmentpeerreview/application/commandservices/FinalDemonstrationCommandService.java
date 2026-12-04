package com.innovify.skillswap.assessmentpeerreview.application.commandservices;

import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.FinalDemonstration;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.CancelFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.ExpireFinalDemonstrationCommand;
import com.innovify.skillswap.assessmentpeerreview.domain.model.commands.StartFinalDemonstrationCommand;
import com.innovify.skillswap.shared.application.Result;

/** Final demonstration command service interface (US28, R5). */
public interface FinalDemonstrationCommandService {

    /**
     * Starts now the final demonstration of a completed path of the student, with the deadline and the instructions
     * of the modality, and assigns a verifier enabled in a skill of the path.
     */
    Result<FinalDemonstration> handle(StartFinalDemonstrationCommand command);

    /** Cancels a demonstration that has no video yet, so the path can start another one. */
    Result<FinalDemonstration> handle(CancelFinalDemonstrationCommand command);

    /** Expires a demonstration whose deadline passed without a video. */
    Result<FinalDemonstration> handle(ExpireFinalDemonstrationCommand command);
}
