package com.innovify.skillswap.assessmentpeerreview.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * The final demonstration of a completed path (US28).
 *
 * @param id             the unique identifier of the demonstration
 * @param studentId      the student
 * @param learningPathId the completed path
 * @param skillTag       the skill of the path the assigned verifier is enabled in
 * @param verifierUserId the assigned verifier
 * @param modality       AdvancedProject or SupervisedExam
 * @param startedAt      when the student started it (UTC)
 * @param dueAt          until when the video is accepted (UTC): startedAt plus 3 days (AdvancedProject) or 24 hours
 *                       (SupervisedExam)
 * @param instructions   what the student has to do: the fixed statement of the modality with the skills of the path
 * @param status         Scheduled (started, waiting for the video), VideoSubmitted, Approved, Rejected, Cancelled or
 *                       Expired (the deadline passed without a video; shown as soon as it passes)
 * @param createdAt      when it was started (UTC)
 * @param updatedAt      when it last changed (UTC)
 * @param hasVideo       whether the student uploaded the video (read it with GET /{id}/video)
 * @param videoContentType the MIME type of the video; null without video
 * @param videoSubmittedAt when the video was uploaded (UTC); null without video
 * @param score          the score the verifier gave with the rubric (0 to 100; 70 or more approves); null until the
 *                       review
 * @param feedback       what the verifier suggests improving; null when there is none
 * @param reviewedAt     when the verifier reviewed it (UTC); null until the review
 */
public record FinalDemonstrationResource(
        int id, int studentId, int learningPathId, String skillTag, int verifierUserId,
        @Schema(allowableValues = {"AdvancedProject", "SupervisedExam"}) String modality,
        Instant startedAt, Instant dueAt, String instructions,
        @Schema(allowableValues = {"Scheduled", "VideoSubmitted", "Approved", "Rejected", "Cancelled", "Expired"})
        String status,
        Instant createdAt, Instant updatedAt,
        boolean hasVideo, String videoContentType, Instant videoSubmittedAt, Integer score, String feedback,
        Instant reviewedAt) {
}
