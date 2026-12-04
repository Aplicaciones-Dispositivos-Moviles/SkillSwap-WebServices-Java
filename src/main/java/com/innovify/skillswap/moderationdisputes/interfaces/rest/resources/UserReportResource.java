package com.innovify.skillswap.moderationdisputes.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What the student gets back when they report the decision on their case (R3). It leaves out who reviews the report
 * and the rest of the dispute, which only the reviewer sees.
 *
 * @param id                 the dispute opened by the report
 * @param status             Pending until a Verificador senior resolves it
 * @param verificationCaseId the reported case
 * @param reason             why the student reported the decision
 */
public record UserReportResource(int id, @Schema(allowableValues = {"Pending", "Resolved"}) String status,
                                 int verificationCaseId, String reason) {
}
