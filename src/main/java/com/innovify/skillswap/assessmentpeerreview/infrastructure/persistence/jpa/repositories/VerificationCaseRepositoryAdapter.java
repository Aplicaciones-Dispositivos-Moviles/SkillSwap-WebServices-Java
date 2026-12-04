package com.innovify.skillswap.assessmentpeerreview.infrastructure.persistence.jpa.repositories;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerificationCase;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.CaseStatus;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.CaseType;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.ReviewDecision;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerificationCaseRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** Implements the domain {@link VerificationCaseRepository} port on top of Spring Data JPA. */
@Repository
public class VerificationCaseRepositoryAdapter implements VerificationCaseRepository {

    /** First key of the advisory locks on the escalations of a student, so they never collide with other locks. */
    static final int STUDENT_ESCALATIONS_LOCK_NAMESPACE = 1002;

    private final VerificationCaseJpaRepository jpaRepository;

    public VerificationCaseRepositoryAdapter(VerificationCaseJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public VerificationCase save(VerificationCase verificationCase) {
        return jpaRepository.saveAndFlush(verificationCase);
    }

    @Override
    public Optional<VerificationCase> findById(int id) {
        return jpaRepository.findById(id);
    }

    @Override
    public Optional<VerificationCase> findByIdForUpdate(int id) {
        return jpaRepository.findForUpdateById(id);
    }

    @Override
    public List<Integer> findOverdueAssignedIds(Instant now) {
        return jpaRepository.findIdsByStatusAndReviewDueAtNotAfter(CaseStatus.ASSIGNED, now);
    }

    @Override
    public List<Integer> findAssignedIdsByVerifierUserId(int verifierUserId) {
        return jpaRepository.findIdsByStatusAndVerifierUserId(CaseStatus.ASSIGNED, verifierUserId);
    }

    @Override
    public List<VerificationCase> findByVerifierUserId(int verifierUserId) {
        return jpaRepository.findByVerifierUserIdOrderByIdDesc(verifierUserId);
    }

    @Override
    public Optional<VerificationCase> findBySubmissionId(int submissionId) {
        return jpaRepository.findBySubmissionId(submissionId);
    }

    @Override
    public Optional<VerificationCase> findOpenByStudentAndNode(int studentId, int pathNodeId) {
        return jpaRepository.findFirstByStudentIdAndPathNodeIdAndStatusNot(studentId, pathNodeId,
                CaseStatus.RESOLVED);
    }

    @Override
    public List<VerificationCase> findPendingBySkillTag(String skillTag) {
        return jpaRepository.findByStatusAndSkillTagOrderByIdAsc(CaseStatus.PENDING, skillTag);
    }

    @Override
    public List<VerificationCase> findRecentApprovedExcludingStudent(int excludedStudentId, String skillTag,
                                                                     int limit) {
        PageRequest page = PageRequest.of(0, limit);
        return skillTag == null
                ? jpaRepository.findByStatusAndDecisionAndStudentIdNotOrderByResolvedAtDescIdDesc(
                        CaseStatus.RESOLVED, ReviewDecision.APPROVED, excludedStudentId, page)
                : jpaRepository.findByStatusAndDecisionAndStudentIdNotAndSkillTagOrderByResolvedAtDescIdDesc(
                        CaseStatus.RESOLVED, ReviewDecision.APPROVED, excludedStudentId, skillTag, page);
    }

    @Override
    public int countOpenedByStudentSince(int studentId, Instant since) {
        // R4: the case of a medium-risk certificate does not use up a monthly escalation.
        return Math.toIntExact(jpaRepository.countByStudentIdAndOpenedAtGreaterThanEqualAndCaseTypeNot(studentId, since,
                CaseType.CERTIFICATE));
    }

    @Override
    public void lockStudentEscalations(int studentId) {
        jpaRepository.lockStudent(STUDENT_ESCALATIONS_LOCK_NAMESPACE, studentId);
    }

    @Override
    public Map<Integer, Integer> countOpenByVerifierUserIds(Collection<Integer> verifierUserIds) {
        Set<Integer> ids = new HashSet<>(verifierUserIds);
        Map<Integer, Integer> counts = new HashMap<>();
        if (ids.isEmpty()) {
            return counts;
        }

        // The unresolved cases of a handful of verifiers are few, so they are counted here.
        for (VerificationCase open : jpaRepository.findByVerifierUserIdInAndStatusNot(ids, CaseStatus.RESOLVED)) {
            counts.merge(open.getVerifierUserId(), 1, Integer::sum);
        }
        return counts;
    }

    @Override
    public Map<Integer, Double> averageResolutionSecondsByVerifier() {
        Map<Integer, Double> averages = new HashMap<>();
        for (Object[] row : jpaRepository.averageResolutionSecondsByVerifier()) {
            averages.put(((Number) row[0]).intValue(), ((Number) row[1]).doubleValue());
        }
        return averages;
    }
}
