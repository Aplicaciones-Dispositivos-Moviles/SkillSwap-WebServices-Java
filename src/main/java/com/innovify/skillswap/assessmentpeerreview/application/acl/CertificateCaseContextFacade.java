package com.innovify.skillswap.assessmentpeerreview.application.acl;

/**
 * Anti-corruption facade through which other bounded contexts (Learning Path Engine) send a medium-risk certificate to
 * a verifier as a case (R4), without depending on the case aggregate.
 */
public interface CertificateCaseContextFacade {

    /**
     * Opens a case of type Certificate for the node and the skill, assigned like any case (an available verifier of
     * the skill, never the student) or pending until one is available. Its deadline is the one of the plan of the
     * student, and it does not use up a monthly escalation. Opening it again for the same certificate answers the
     * case already opened. It joins the transaction of the caller, if any.
     */
    CertificateCaseOpening openCertificateCase(int studentId, int pathNodeId, String skillTag, int certificateId);
}
