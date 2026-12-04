package com.innovify.skillswap.assessmentpeerreview.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The student starts the final demonstration of a completed path now.
 *
 * @param learningPathId the completed path
 * @param modality       AdvancedProject (an advanced project, 3 days to upload the video) or SupervisedExam (an exam
 *                       recorded on video, 24 hours)
 */
public record StartFinalDemonstrationResource(
        Integer learningPathId,
        @Schema(allowableValues = {"AdvancedProject", "SupervisedExam"}) String modality) {
}
