package com.innovify.skillswap.assessmentpeerreview.application.acl;

/**
 * What Moderation &amp; Disputes needs to know about a verification case that a student reports: who owns it, who
 * decided it and what they decided, without depending on the case aggregate.
 *
 * @param caseId         the case
 * @param studentId      the student who owns the case
 * @param verifierUserId the verifier who decided the case; null while nobody did
 * @param resolved       whether the case is resolved
 * @param decision       Approved or Rejected; null while the case is not resolved
 * @param rubricNotes    the notes of the verifier; null while the case is not resolved
 */
public record ReportableCaseView(int caseId, int studentId, Integer verifierUserId, boolean resolved,
                                 String decision, String rubricNotes) {
}
