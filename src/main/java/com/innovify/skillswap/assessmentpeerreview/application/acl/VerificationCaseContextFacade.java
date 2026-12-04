package com.innovify.skillswap.assessmentpeerreview.application.acl;

import java.util.Optional;

/**
 * Anti-corruption facade through which other bounded contexts (Moderation &amp; Disputes) read a verification case,
 * without depending on its aggregate or repository.
 */
public interface VerificationCaseContextFacade {

    /** The case as a student can report it; empty when it does not exist. */
    Optional<ReportableCaseView> getReportableCase(int caseId);
}
