package com.innovify.skillswap.assessmentpeerreview.application.internal;

import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import java.util.Collection;
import java.util.Optional;

/**
 * Enables a student as a verifier (R1): it happens only when their final demonstration is approved, for every skill
 * of the completed path. Being a verifier is not a role, so it is the verifier profile that is created or extended.
 */
public interface VerifierEnablementService {

    /**
     * Creates the verifier profile of the user with the skills, or adds the skills to the profile they already have,
     * and assigns right away the pending cases of those skills. A revoked profile is left as it is. Must run inside
     * the caller's transaction.
     *
     * @return the stored profile; empty when the profile is revoked or there is no skill
     */
    Optional<VerifierProfile> enable(int userId, Collection<String> skillTags);
}
