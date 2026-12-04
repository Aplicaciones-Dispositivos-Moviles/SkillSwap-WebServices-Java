package com.innovify.skillswap.moderationdisputes.interfaces.rest;

import com.innovify.skillswap.iam.domain.model.aggregates.User;
import com.innovify.skillswap.moderationdisputes.application.commandservices.DisputeCommandService;
import com.innovify.skillswap.moderationdisputes.domain.model.commands.ReportVerifierDecisionCommand;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.resources.ReportVerificationCaseResource;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.resources.UserReportResource;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.transform.DisputeResourceAssemblers;
import com.innovify.skillswap.moderationdisputes.interfaces.rest.transform.ModerationDisputesActionResultAssembler;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reports of a student against the decision on their verification case (R3). The report is a dispute of Moderation
 * &amp; Disputes, so it lives in this context even though its path hangs from the case.
 */
@RestController
@RequestMapping("/api/v1/verification-cases")
public class VerificationCaseReportsController {

    private final DisputeCommandService commandService;

    public VerificationCaseReportsController(DisputeCommandService commandService) {
        this.commandService = commandService;
    }

    /**
     * The student of a resolved case reports the decision of the verifier who resolved it, e.g. because they did not
     * look at the evidence or their notes are offensive. It opens a dispute (UserReport) against that verifier,
     * assigned to a Verificador senior first, who dismisses it or sanctions the verifier. 201 with the id, status,
     * case and reason of the report (who reviews it is not shown to the student); 400
     * (reason empty or over 1000 characters), 403 (not the student of the case), 404 or 409 (the case is not resolved
     * or was already reported).
     */
    @PostMapping("/{id:\\d+}/report")
    @PreAuthorize("hasRole('STUDENT')")
    @ApiResponse(responseCode = "201", content = @Content(schema = @Schema(implementation = UserReportResource.class)))
    public ResponseEntity<?> report(@PathVariable int id,
                                    @RequestBody(required = false) ReportVerificationCaseResource resource,
                                    @AuthenticationPrincipal User actor) {
        String reason = resource == null || resource.reason() == null ? "" : resource.reason();
        var result = commandService.handle(new ReportVerifierDecisionCommand(id, actor.getId(), reason));
        return ModerationDisputesActionResultAssembler.toResponse(result,
                dispute -> ResponseEntity.status(HttpStatus.CREATED).body(DisputeResourceAssemblers.toUserReportResource(dispute)));
    }
}
