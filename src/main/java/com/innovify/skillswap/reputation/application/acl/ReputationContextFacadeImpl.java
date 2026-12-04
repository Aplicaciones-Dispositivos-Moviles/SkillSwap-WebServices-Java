package com.innovify.skillswap.reputation.application.acl;

import com.innovify.skillswap.assessmentpeerreview.application.acl.VerifierProfileContextFacade;
import com.innovify.skillswap.reputation.domain.model.aggregates.VerifierReliability;
import com.innovify.skillswap.reputation.domain.repositories.VerifierReliabilityRepository;
import com.innovify.skillswap.reputation.domain.services.VerifierReliabilityCalculator;
import java.util.Collection;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Facade implementation over the reliability repository. Whether a verifier is a founder (R2) is read from their
 * verifier profile, so seniority is always computed, never stored.
 */
public class ReputationContextFacadeImpl implements ReputationContextFacade {

    private final VerifierReliabilityRepository reliabilityRepository;
    private final VerifierProfileContextFacade verifierProfileFacade;
    private final VerifierReliabilityCalculator reliabilityCalculator;

    public ReputationContextFacadeImpl(VerifierReliabilityRepository reliabilityRepository,
                                       VerifierProfileContextFacade verifierProfileFacade,
                                       VerifierReliabilityCalculator reliabilityCalculator) {
        this.reliabilityRepository = reliabilityRepository;
        this.verifierProfileFacade = verifierProfileFacade;
        this.reliabilityCalculator = reliabilityCalculator;
    }

    @Override
    public boolean isSeniorVerifier(int userId) {
        return reliabilityRepository.findByVerifierUserId(userId)
                .map(reliability -> reliability.isSeniorVerifier(verifierProfileFacade.isFounder(userId)))
                .orElse(false);
    }

    @Override
    public OptionalInt reliabilityOf(int userId) {
        return reliabilityRepository.findByVerifierUserId(userId)
                .map(reliability -> OptionalInt.of(reliability.getScore().value()))
                .orElseGet(OptionalInt::empty);
    }

    @Override
    public Set<Integer> findSeniorVerifiers(Collection<Integer> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Set.of();
        }
        Set<Integer> founders = verifierProfileFacade.findFounderUserIds();
        return reliabilityRepository.findByVerifierUserIds(Set.copyOf(userIds)).stream()
                .filter(reliability -> reliability.isSeniorVerifier(
                        founders.contains(reliability.getVerifierUserId())))
                .map(VerifierReliability::getVerifierUserId)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void applySanction(int verifierUserId) {
        VerifierReliability reliability = reliabilityRepository.findByVerifierUserId(verifierUserId)
                .orElseGet(() -> new VerifierReliability(verifierUserId));
        reliability.applySanction(reliabilityCalculator);
        VerifierReliability saved = reliabilityRepository.save(reliability);
        // The rating shown in the verifier profile follows the reliability, in the same transaction.
        verifierProfileFacade.updateRating(verifierUserId, saved.getScore().value());
    }
}
