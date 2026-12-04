package com.innovify.skillswap.assessmentpeerreview.application.internal;

import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerifierProfileRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Reuses the profile rules (the constructor and {@link VerifierProfile#addSkill}) and the regular assignment of the
 * pending cases ({@link CaseAssignmentService#assignPending}), as the former profile creation did.
 */
@Service
public class VerifierEnablementServiceImpl implements VerifierEnablementService {

    private final VerifierProfileRepository profileRepository;
    private final CaseAssignmentService caseAssignmentService;

    public VerifierEnablementServiceImpl(VerifierProfileRepository profileRepository,
                                         CaseAssignmentService caseAssignmentService) {
        this.profileRepository = profileRepository;
        this.caseAssignmentService = caseAssignmentService;
    }

    @Override
    public Optional<VerifierProfile> enable(int userId, Collection<String> skillTags) {
        List<String> skills = skillTags == null ? List.of() : skillTags.stream()
                .filter(tag -> tag != null && !tag.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
        if (skills.isEmpty()) {
            return Optional.empty();
        }

        Optional<VerifierProfile> existing = profileRepository.findByUserId(userId);
        if (existing.isPresent() && !existing.get().isVerified()) {
            // Moderation revoked the profile: passing a demonstration does not restore it.
            return Optional.empty();
        }
        VerifierProfile profile = existing.orElseGet(() -> new VerifierProfile(userId, skills.get(0)));
        skills.forEach(profile::addSkill);

        VerifierProfile stored = profileRepository.save(profile);
        caseAssignmentService.assignPending(skills);
        return Optional.of(stored);
    }
}
