package com.innovify.skillswap.reputation.domain.services;

import com.innovify.skillswap.reputation.domain.model.valueobjects.ReliabilityScore;
import com.innovify.skillswap.reputation.domain.model.valueobjects.VerifierRank;

/**
 * Who is a Verificador senior: a verifier whose reliability is 90 or more on the 0 to 100 scale and who either has
 * the Gold rank (100 resolved cases or more) or is a founder, one of the verifiers the team enabled at launch (R2). A
 * founder whose reliability falls under 90 is not senior. It is not a role of the account: it is earned, and lost,
 * with the record of the verifier, so it is always calculated from it.
 */
public final class SeniorVerifierPolicy {

    public static final int MIN_RELIABILITY = 90;

    private SeniorVerifierPolicy() {
    }

    public static boolean isSenior(int resolvedCasesCount, ReliabilityScore reliability, boolean founder) {
        return reliability != null
                && reliability.value() >= MIN_RELIABILITY
                && (founder || VerifierRank.fromResolvedCases(resolvedCasesCount) == VerifierRank.GOLD);
    }
}
