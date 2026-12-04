package com.innovify.skillswap.assessmentpeerreview.application.acl;

import com.innovify.skillswap.assessmentpeerreview.application.internal.CaseAssignmentService;
import com.innovify.skillswap.assessmentpeerreview.application.internal.ReviewDeadlineResolver;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerificationCase;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerificationCaseRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Facade implementation over the verification cases and their assignment. */
@Service
public class CertificateCaseContextFacadeImpl implements CertificateCaseContextFacade {

    private final VerificationCaseRepository caseRepository;
    private final CaseAssignmentService assignmentService;
    private final ReviewDeadlineResolver deadlineResolver;

    public CertificateCaseContextFacadeImpl(VerificationCaseRepository caseRepository,
                                            CaseAssignmentService assignmentService,
                                            ReviewDeadlineResolver deadlineResolver) {
        this.caseRepository = caseRepository;
        this.assignmentService = assignmentService;
        this.deadlineResolver = deadlineResolver;
    }

    @Override
    public CertificateCaseOpening openCertificateCase(int studentId, int pathNodeId, String skillTag,
                                                      int certificateId) {
        Optional<VerificationCase> open = caseRepository.findOpenByStudentAndNode(studentId, pathNodeId);
        if (open.isPresent()) {
            return Integer.valueOf(certificateId).equals(open.get().getCertificateId())
                    ? new CertificateCaseOpening(CertificateCaseOpening.Outcome.OPENED, open.get().getId())
                    : new CertificateCaseOpening(CertificateCaseOpening.Outcome.NODE_HAS_OPEN_CASE, null);
        }

        VerificationCase opened = VerificationCase.forCertificate(certificateId, studentId, pathNodeId, skillTag,
                deadlineResolver.forStudent(studentId));
        boolean assigned = assignmentService.tryAssign(opened);
        VerificationCase saved = caseRepository.save(opened);
        if (assigned) {
            assignmentService.announceAssignment(saved);
        }
        return new CertificateCaseOpening(CertificateCaseOpening.Outcome.OPENED, saved.getId());
    }
}
