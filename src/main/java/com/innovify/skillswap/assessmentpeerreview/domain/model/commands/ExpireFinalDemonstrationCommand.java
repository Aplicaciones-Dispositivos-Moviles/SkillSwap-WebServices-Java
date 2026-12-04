package com.innovify.skillswap.assessmentpeerreview.domain.model.commands;

/**
 * The deadline of a demonstration passed without a video, so it expires (sent by the scheduler).
 *
 * @param demonstrationId the demonstration
 */
public record ExpireFinalDemonstrationCommand(int demonstrationId) {
}
