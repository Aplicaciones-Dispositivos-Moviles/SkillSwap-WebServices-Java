package com.innovify.skillswap.assessmentpeerreview.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * A verification case. The verifier who rejected it before an appeal is deliberately not part of it.
 *
 * @param id             the case
 * @param attemptId      the attempt that opened it; null when a mini-project delivery opened it
 * @param submissionId   the mini-project delivery that opened it; null when an attempt opened it
 * @param studentId      the student under review
 * @param verifierUserId the assigned verifier; null while it is pending
 * @param pathNodeId     the node the student wants to demonstrate
 * @param skillTag       the skill under review
 * @param caseType       Quiz, MiniProject or Certificate: what the student handed in for review (Certificate: a
 *                       medium-risk certificate linked to the node, R4)
 * @param status         Pending, Assigned or Resolved
 * @param decision       Approved or Rejected; null until resolved
 * @param rubricNotes    the notes of the verifier; null until resolved
 * @param evidenceUrl    the link to the student's repository or portfolio, if any; for a Certificate case, a
 *                       temporary signed link to the certificate file (expires in 15 minutes)
 * @param appealCount    how many times the student appealed the case (0 or 1)
 * @param openedAt       when the case was opened (UTC)
 * @param reviewDueAt    when the review is due (UTC): 48 hours or 5 business days after opening, by the plan the
 *                       student had then; null for the cases opened before the plans
 * @param assignedAt     when it was assigned (UTC)
 * @param resolvedAt     when it was resolved (UTC)
 * @param reported       whether the student already reported the decision on the case (R3); a case is reported once
 * @param certificateId  the certificate under review in a Certificate case; null for the other cases
 */
public record VerificationCaseResource(int id, Integer attemptId, Integer submissionId, int studentId, Integer verifierUserId,
                                       int pathNodeId, String skillTag,
                                       @Schema(allowableValues = {"Quiz", "MiniProject", "Certificate"}) String caseType,
                                       String status, String decision, String rubricNotes, String evidenceUrl,
                                       int appealCount, Instant openedAt, Instant reviewDueAt, Instant assignedAt,
                                       Instant resolvedAt, boolean reported,
                                       @Schema(nullable = true) Integer certificateId) {
}
