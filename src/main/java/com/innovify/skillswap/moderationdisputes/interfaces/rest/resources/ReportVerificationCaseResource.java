package com.innovify.skillswap.moderationdisputes.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The report of a student against the decision on their case.
 *
 * @param reason why the decision is reported, e.g. the verifier did not look at the evidence or the notes are
 *               offensive (1 to 1000 characters)
 */
public record ReportVerificationCaseResource(@Schema(minLength = 1, maxLength = 1000) String reason) {
}
