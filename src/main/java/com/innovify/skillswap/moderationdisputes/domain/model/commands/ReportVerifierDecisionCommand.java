package com.innovify.skillswap.moderationdisputes.domain.model.commands;

/**
 * A student reports the decision of the verifier who resolved their case (R3).
 *
 * @param caseId    the verification case
 * @param studentId the student who reports it, who must own the case
 * @param reason    why, from 1 to 1000 characters
 */
public record ReportVerifierDecisionCommand(int caseId, int studentId, String reason) {
}
