package com.innovify.skillswap.assessmentpeerreview.application.internal;

import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerificationCase;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.model.events.VerificationCaseAssigned;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerificationCaseRepository;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerifierProfileRepository;
import com.innovify.skillswap.assessmentpeerreview.domain.services.VerifierCandidate;
import com.innovify.skillswap.assessmentpeerreview.domain.services.VerifierMatcher;
import com.innovify.skillswap.shared.domain.events.DomainEventPublisher;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class CaseAssignmentServiceImpl implements CaseAssignmentService {

    private final VerifierProfileRepository profileRepository;
    private final VerificationCaseRepository caseRepository;
    private final VerifierMatcher verifierMatcher;
    private final DomainEventPublisher eventPublisher;

    public CaseAssignmentServiceImpl(VerifierProfileRepository profileRepository,
                                     VerificationCaseRepository caseRepository,
                                     VerifierMatcher verifierMatcher,
                                     DomainEventPublisher eventPublisher) {
        this.profileRepository = profileRepository;
        this.caseRepository = caseRepository;
        this.verifierMatcher = verifierMatcher;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public boolean tryAssign(VerificationCase verificationCase) {
        Optional<VerifierProfile> chosen = choose(verificationCase, partiesOf(verificationCase));
        if (chosen.isEmpty()) {
            return false;
        }

        verificationCase.assignVerifier(chosen.get().getVerifierUserId());
        return true;
    }

    @Override
    public Optional<Integer> findReplacementVerifier(VerificationCase verificationCase) {
        Set<Integer> excluded = partiesOf(verificationCase);
        if (verificationCase.getVerifierUserId() != null) {
            excluded.add(verificationCase.getVerifierUserId());
        }
        return choose(verificationCase, excluded).map(VerifierProfile::getVerifierUserId);
    }

    /** The parties of the case never review it: its student and, after an appeal, the first verifier. */
    private static Set<Integer> partiesOf(VerificationCase verificationCase) {
        Set<Integer> excluded = new HashSet<>();
        excluded.add(verificationCase.getStudentId());
        if (verificationCase.getPreviousVerifierUserId() != null) {
            excluded.add(verificationCase.getPreviousVerifierUserId());
        }
        return excluded;
    }

    private Optional<VerifierProfile> choose(VerificationCase verificationCase, Set<Integer> excluded) {
        List<VerifierProfile> profiles = profileRepository.findEnabledBySkillTag(verificationCase.getSkillTag());
        if (profiles.isEmpty()) {
            return Optional.empty();
        }

        Map<Integer, Integer> openCases = caseRepository.countOpenByVerifierUserIds(
                profiles.stream().map(VerifierProfile::getVerifierUserId).toList());
        List<VerifierCandidate> candidates = profiles.stream()
                .map(profile -> new VerifierCandidate(profile,
                        openCases.getOrDefault(profile.getVerifierUserId(), 0)))
                .toList();
        return verifierMatcher.findVerifier(verificationCase.getSkillTag(), excluded, candidates);
    }

    @Override
    public int assignPending(Iterable<String> skillTags) {
        Set<String> distinct = new LinkedHashSet<>();
        skillTags.forEach(distinct::add);

        int assigned = 0;
        for (String skillTag : distinct) {
            for (VerificationCase verificationCase : caseRepository.findPendingBySkillTag(skillTag)) {
                if (!tryAssign(verificationCase)) {
                    continue;
                }
                announceAssignment(caseRepository.save(verificationCase));
                assigned++;
            }
        }
        return assigned;
    }

    /** Inside a transaction the publisher runs the handlers after the commit, so nothing is announced on a rollback. */
    @Override
    public void announceAssignment(VerificationCase stored) {
        if (stored.getVerifierUserId() == null) {
            return;
        }
        eventPublisher.publish(new VerificationCaseAssigned(stored.getId(), stored.getVerifierUserId(),
                stored.getSkillTag(), stored.getCaseType(), stored.getReviewDueAt()));
    }
}
