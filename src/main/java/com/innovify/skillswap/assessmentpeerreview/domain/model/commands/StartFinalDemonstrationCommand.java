package com.innovify.skillswap.assessmentpeerreview.domain.model.commands;

import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.DemonstrationModality;

/**
 * A student starts the final demonstration of a completed path now; the time limit of the modality starts to run.
 *
 * @param studentId      the student (the authenticated user)
 * @param learningPathId the completed path
 * @param modality       advanced project (3 days) or supervised exam (24 hours)
 */
public record StartFinalDemonstrationCommand(int studentId, int learningPathId, DemonstrationModality modality) {
}
