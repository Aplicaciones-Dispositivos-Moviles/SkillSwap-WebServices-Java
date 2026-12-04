package com.innovify.skillswap.learningpathengine.application.fakes;

import com.innovify.skillswap.assessmentpeerreview.application.acl.CertificateCaseContextFacade;
import com.innovify.skillswap.assessmentpeerreview.application.acl.CertificateCaseOpening;
import java.util.ArrayList;
import java.util.List;

/** Opens the cases of medium-risk certificates in memory, recording each request. */
public class FakeCertificateCaseContextFacade implements CertificateCaseContextFacade {

    /** A request to open a case. */
    public record Request(int studentId, int pathNodeId, String skillTag, int certificateId) {
    }

    private final List<Request> requests = new ArrayList<>();
    private boolean nodeHasOpenCase;

    public List<Request> requests() {
        return requests;
    }

    /** Makes every following request find another case open on the node. */
    public void nodeHasOpenCase() {
        this.nodeHasOpenCase = true;
    }

    @Override
    public CertificateCaseOpening openCertificateCase(int studentId, int pathNodeId, String skillTag,
                                                      int certificateId) {
        requests.add(new Request(studentId, pathNodeId, skillTag, certificateId));
        return nodeHasOpenCase
                ? new CertificateCaseOpening(CertificateCaseOpening.Outcome.NODE_HAS_OPEN_CASE, null)
                : new CertificateCaseOpening(CertificateCaseOpening.Outcome.OPENED, 100 + requests.size());
    }
}
