package com.innovify.skillswap.assessmentpeerreview.application.acl;

import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerificationCaseRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Facade implementation over the verification case repository. */
@Service
public class VerificationCaseContextFacadeImpl implements VerificationCaseContextFacade {

    private final VerificationCaseRepository caseRepository;

    public VerificationCaseContextFacadeImpl(VerificationCaseRepository caseRepository) {
        this.caseRepository = caseRepository;
    }

    @Override
    public Optional<ReportableCaseView> getReportableCase(int caseId) {
        return caseRepository.findById(caseId).map(verificationCase -> new ReportableCaseView(
                verificationCase.getId(), verificationCase.getStudentId(), verificationCase.getVerifierUserId(),
                !verificationCase.isOpen(),
                verificationCase.getDecision() == null ? null : verificationCase.getDecision().value(),
                verificationCase.getRubricNotes()));
    }
}
