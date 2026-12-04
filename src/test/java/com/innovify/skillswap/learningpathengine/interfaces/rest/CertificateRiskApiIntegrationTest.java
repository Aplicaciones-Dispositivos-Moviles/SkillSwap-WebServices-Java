package com.innovify.skillswap.learningpathengine.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerificationCaseRepository;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerifierProfileRepository;
import com.innovify.skillswap.iam.TestData;
import com.innovify.skillswap.iam.application.internal.outboundservices.TokenGenerator;
import com.innovify.skillswap.iam.domain.model.aggregates.User;
import com.innovify.skillswap.iam.domain.model.valueobjects.UserRole;
import com.innovify.skillswap.iam.domain.repositories.UserRepository;
import com.innovify.skillswap.shared.infrastructure.json.Json;
import com.innovify.skillswap.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * R4: what a certificate does depends on its risk. Low risk (under 20) is Verified on its own and linking it to a
 * node completes the node; medium risk (20 to 49) opens a case of type Certificate when it is linked, which a
 * verifier of the skill approves or rejects; high risk (50 or more) is still Suspicious and cannot be linked. Real
 * security, services and PostgreSQL.
 */
class CertificateRiskApiIntegrationTest extends PostgresIntegrationTest {

    private static final String GOAL = "quiero aprender a construir APIs REST con autenticación JWT";
    private static final String SKILL = "networking-basics";
    private static final String COURSE = "Redes de computadoras";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenGenerator tokenGenerator;

    @Autowired
    private VerifierProfileRepository profileRepository;

    @Autowired
    private VerificationCaseRepository caseRepository;

    private MockMvc mockMvc;
    private User ana;
    private User bob;
    private User vera;
    private String anaToken;
    private String bobToken;
    private String veraToken;
    private int fileSeed;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        ana = userRepository.save(TestData.newUser("ana", "ana@upc.edu.pe", UserRole.STUDENT));
        bob = userRepository.save(TestData.newUser("bob", "bob@upc.edu.pe", UserRole.STUDENT));
        vera = userRepository.save(TestData.newUser("vera", "vera@upc.edu.pe", UserRole.STUDENT));
        anaToken = tokenGenerator.generateToken(ana);
        bobToken = tokenGenerator.generateToken(bob);
        veraToken = tokenGenerator.generateToken(vera);
        profileRepository.save(new VerifierProfile(vera.getId(), SKILL));
    }

    // ---------- Helpers ----------

    private MvcResult call(MockHttpServletRequestBuilder request, String token, Object json) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(Json.write(json));
        }
        return mockMvc.perform(request).andReturn();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static <T> T read(MvcResult result, String path) throws Exception {
        return JsonPath.read(body(result), path);
    }

    private static int status(MvcResult result) {
        return result.getResponse().getStatus();
    }

    private byte[] newFile() {
        byte[] header = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        byte[] seed = ("risk-certificate-" + (++fileSeed)).getBytes(StandardCharsets.UTF_8);
        byte[] file = new byte[header.length + seed.length];
        System.arraycopy(header, 0, file, 0, header.length);
        System.arraycopy(seed, 0, file, header.length, seed.length);
        return file;
    }

    private MvcResult upload(String token, byte[] file, String certificateNumber) throws Exception {
        var request = multipart("/api/v1/certificates")
                .file(new MockMultipartFile("file", "certificate", "image/jpeg", file))
                .param("holderName", "Ana Perez")
                .param("institutionName", "Coursera")
                .param("courseName", COURSE)
                .param("issueDate", "2025-03-10")
                .param("ocrText", "Certificado de " + COURSE);
        if (certificateNumber != null) {
            request.param("certificateNumber", certificateNumber);
        }
        return mockMvc.perform(request.header("Authorization", "Bearer " + token)).andReturn();
    }

    /** A low-risk certificate of Ana (score 0). */
    private MvcResult uploadLowRisk() throws Exception {
        MvcResult result = upload(anaToken, newFile(), null);
        assertThat(status(result)).as(body(result)).isEqualTo(201);
        return result;
    }

    /** A medium-risk certificate of Ana: Bob registered the same certificate number before (score 30). */
    private int uploadMediumRisk() throws Exception {
        assertThat(status(upload(bobToken, newFile(), "CN-2025-0001"))).isEqualTo(201);
        MvcResult result = upload(anaToken, newFile(), "CN-2025-0001");
        assertThat(status(result)).as(body(result)).isEqualTo(201);
        assertThat((String) read(result, "$.status")).isEqualTo("Unverified");
        return read(result, "$.id");
    }

    /** A high-risk certificate of Ana: Bob registered the same file before. */
    private int uploadHighRisk() throws Exception {
        byte[] file = newFile();
        assertThat(status(upload(bobToken, file, null))).isEqualTo(201);
        MvcResult result = upload(anaToken, file, null);
        assertThat((String) read(result, "$.status")).isEqualTo("Suspicious");
        return read(result, "$.id");
    }

    private int nodeId() throws Exception {
        MvcResult path = call(get("/api/v1/learning-paths/" + ana.getId()), anaToken, null);
        if (status(path) == 404) {
            assertThat(status(call(post("/api/v1/learning-paths"), anaToken, Map.of("goal", GOAL)))).isEqualTo(201);
            path = call(get("/api/v1/learning-paths/" + ana.getId()), anaToken, null);
        }
        List<Integer> ids = read(path, "$.nodes[?(@.skillTag=='" + SKILL + "')].id");
        return ids.get(0);
    }

    private String nodeStatus(int nodeId) throws Exception {
        MvcResult path = call(get("/api/v1/learning-paths/" + ana.getId()), anaToken, null);
        List<String> statuses = read(path, "$.nodes[?(@.id==" + nodeId + ")].status");
        return statuses.get(0);
    }

    private MvcResult link(int nodeId, int certificateId) throws Exception {
        return call(post("/api/v1/path-nodes/" + nodeId + "/certificate"), anaToken,
                Map.of("certificateId", certificateId));
    }

    private String certificateStatus(int certificateId) throws Exception {
        return read(call(get("/api/v1/certificates/" + certificateId), anaToken, null), "$.status");
    }

    /** Links a medium-risk certificate to the node and answers the case it opened. */
    private int openCertificateCase(int nodeId, int certificateId) throws Exception {
        MvcResult linked = link(nodeId, certificateId);
        assertThat(status(linked)).as(body(linked)).isEqualTo(200);
        return read(linked, "$.verificationCaseId");
    }

    private MvcResult decide(int caseId, String decision) throws Exception {
        return call(patch("/api/v1/verification-cases/" + caseId + "/decision"), veraToken,
                Map.of("decision", decision, "rubricNotes", "The certificate matches the issuer records."));
    }

    // ---------- Low risk ----------

    @Test
    @DisplayName("R4: a low-risk certificate is Verified on its own when it is uploaded")
    void upload_lowRisk_isVerified() throws Exception {
        MvcResult result = uploadLowRisk();

        assertThat((String) read(result, "$.status")).isEqualTo("Verified");
        assertThat((String) read(result, "$.verifiedAt")).isNotNull();
    }

    @Test
    @DisplayName("R4: linking a low-risk certificate that covers the skill completes the node, with no case")
    void link_lowRisk_completesTheNode() throws Exception {
        int nodeId = nodeId();
        int certificateId = read(uploadLowRisk(), "$.id");
        assertThat(nodeStatus(nodeId)).isNotEqualTo("Completed");

        MvcResult result = link(nodeId, certificateId);

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.certificateStatus")).isEqualTo("Verified");
        assertThat((Object) read(result, "$.verificationCaseId")).isNull();
        assertThat((String) read(result, "$.node.status")).isEqualTo("Completed");
        assertThat(nodeStatus(nodeId)).isEqualTo("Completed");
        assertThat(queryString("SELECT count(*) FROM verification_cases")).isEqualTo("0");
    }

    // ---------- Certificates stored before risk routing ----------

    /** Turns a certificate back into one stored before R4: Unverified, whatever its risk. */
    private void makeLegacyUnverified(int certificateId) throws Exception {
        execute("UPDATE certificates SET status = 'Unverified', verified_at = NULL WHERE id = " + certificateId);
    }

    @Test
    @DisplayName("R4: linking an old Unverified certificate whose risk is still low verifies it and completes the node")
    void link_legacyLowRisk_isReassessedAndCompletesTheNode() throws Exception {
        int nodeId = nodeId();
        int certificateId = read(uploadLowRisk(), "$.id");
        makeLegacyUnverified(certificateId);

        MvcResult result = link(nodeId, certificateId);

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.certificateStatus")).isEqualTo("Verified");
        assertThat((String) read(result, "$.node.status")).isEqualTo("Completed");
        assertThat(certificateStatus(certificateId)).isEqualTo("Verified");
        assertThat(queryString("SELECT verified_at IS NOT NULL FROM certificates WHERE id = " + certificateId))
                .isEqualTo("t");
        assertThat(queryString("SELECT count(*) FROM verification_cases")).isEqualTo("0");
    }

    @Test
    @DisplayName("R4: an old Unverified certificate is scored again with today's data, so a new duplicate opens a case")
    void link_legacyCertificateNowDuplicated_opensACertificateCase() throws Exception {
        int nodeId = nodeId();
        MvcResult uploaded = upload(anaToken, newFile(), "CN-2024-0042");
        assertThat((String) read(uploaded, "$.status")).isEqualTo("Verified");
        int certificateId = read(uploaded, "$.id");
        makeLegacyUnverified(certificateId);
        // Bob registers the same certificate number afterwards (+30, medium risk).
        assertThat(status(upload(bobToken, newFile(), "CN-2024-0042"))).isEqualTo(201);

        MvcResult result = link(nodeId, certificateId);

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.certificateStatus")).isEqualTo("UnderReview");
        assertThat((Object) read(result, "$.verificationCaseId")).isNotNull();
        assertThat(nodeStatus(nodeId)).isNotEqualTo("Completed");
        assertThat(queryString("SELECT risk_score FROM certificates WHERE id = " + certificateId)).isEqualTo("30");
    }

    @Test
    @DisplayName("R4: an old Unverified certificate whose file was registered by someone else since is Suspicious "
            + "and cannot be linked")
    void link_legacyCertificateNowHighRisk_isSuspiciousAndReturns409() throws Exception {
        int nodeId = nodeId();
        byte[] file = newFile();
        MvcResult uploaded = upload(anaToken, file, null);
        int certificateId = read(uploaded, "$.id");
        makeLegacyUnverified(certificateId);
        // Bob registers the same file afterwards (+50, high risk).
        assertThat(status(upload(bobToken, file, null))).isEqualTo(201);

        MvcResult result = link(nodeId, certificateId);

        assertThat(status(result)).as(body(result)).isEqualTo(409);
        assertThat((String) read(result, "$.title")).isEqualTo("CertificateNotVerified");
        assertThat(certificateStatus(certificateId)).isEqualTo("Suspicious");
        assertThat(nodeStatus(nodeId)).isNotEqualTo("Completed");
        assertThat(queryString("SELECT count(*) FROM verification_cases")).isEqualTo("0");
    }

    // ---------- Medium risk ----------

    @Test
    @DisplayName("R4: linking a medium-risk certificate opens a Certificate case assigned to a verifier of the skill")
    void link_mediumRisk_opensACertificateCase() throws Exception {
        int certificateId = uploadMediumRisk();
        int nodeId = nodeId();

        MvcResult result = link(nodeId, certificateId);

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.certificateStatus")).isEqualTo("UnderReview");
        int caseId = read(result, "$.verificationCaseId");
        assertThat(nodeStatus(nodeId)).isNotEqualTo("Completed");
        assertThat(certificateStatus(certificateId)).isEqualTo("UnderReview");

        MvcResult opened = call(get("/api/v1/verification-cases/" + caseId), veraToken, null);
        assertThat(status(opened)).as(body(opened)).isEqualTo(200);
        assertThat((String) read(opened, "$.verificationCase.caseType")).isEqualTo("Certificate");
        assertThat((Integer) read(opened, "$.verificationCase.certificateId")).isEqualTo(certificateId);
        assertThat((Integer) read(opened, "$.verificationCase.verifierUserId")).isEqualTo(vera.getId());
        assertThat((Integer) read(opened, "$.verificationCase.pathNodeId")).isEqualTo(nodeId);
        assertThat((String) read(opened, "$.verificationCase.skillTag")).isEqualTo(SKILL);
        assertThat((String) read(opened, "$.verificationCase.evidenceUrl")).isNotBlank();
        // It does not use up a monthly escalation of the student.
        assertThat(caseRepository.countOpenedByStudentSince(ana.getId(),
                Instant.now().minus(30, ChronoUnit.DAYS))).isZero();
    }

    @Test
    @DisplayName("R4: approving the case verifies the certificate, completes the node and pays the verifier 25")
    void approve_certificateCase_verifiesAndCompletesTheNode() throws Exception {
        int certificateId = uploadMediumRisk();
        int nodeId = nodeId();
        int caseId = openCertificateCase(nodeId, certificateId);

        MvcResult result = decide(caseId, "Approved");

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat(certificateStatus(certificateId)).isEqualTo("Verified");
        assertThat(nodeStatus(nodeId)).isEqualTo("Completed");
        assertThat(queryString("SELECT balance FROM wallets WHERE wallet_owner_id = " + vera.getId()))
                .isEqualTo("25");
    }

    @Test
    @DisplayName("R4: rejecting the case rejects the certificate and leaves the node as it was")
    void reject_certificateCase_rejectsTheCertificate() throws Exception {
        int certificateId = uploadMediumRisk();
        int nodeId = nodeId();
        String before = nodeStatus(nodeId);
        int caseId = openCertificateCase(nodeId, certificateId);

        MvcResult result = decide(caseId, "Rejected");

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat(certificateStatus(certificateId)).isEqualTo("Rejected");
        assertThat(nodeStatus(nodeId)).isEqualTo(before);
        // The rejection already rejected the certificate: the case is not appealed (it was never appealed either).
        MvcResult appeal = call(post("/api/v1/verification-cases/" + caseId + "/appeal"), anaToken, null);
        assertThat(status(appeal)).isEqualTo(409);
        assertThat((String) read(appeal, "$.title")).isEqualTo("CaseNotAppealable");
    }

    @Test
    @DisplayName("R4: the certificate is the evidence of its case, so the case takes no other link (409)")
    void attachEvidence_toACertificateCase_returns409AndKeepsTheCertificateAsEvidence() throws Exception {
        int certificateId = uploadMediumRisk();
        int caseId = openCertificateCase(nodeId(), certificateId);

        MvcResult result = call(put("/api/v1/verification-cases/" + caseId + "/evidence"), anaToken,
                Map.of("evidenceUrl", "https://github.com/ana/redes"));

        assertThat(status(result)).as(body(result)).isEqualTo(409);
        assertThat((String) read(result, "$.title")).isEqualTo("CaseEvidenceNotAccepted");
        assertThat(queryString("SELECT evidence_url FROM verification_cases WHERE id = " + caseId)).isNull();
        MvcResult opened = call(get("/api/v1/verification-cases/" + caseId), veraToken, null);
        assertThat((String) read(opened, "$.verificationCase.evidenceUrl")).isNotBlank()
                .doesNotContain("github.com/ana/redes");
    }

    @Test
    @DisplayName("R4: a certificate under review cannot be linked again")
    void link_certificateUnderReview_returns409() throws Exception {
        int certificateId = uploadMediumRisk();
        int nodeId = nodeId();
        openCertificateCase(nodeId, certificateId);

        MvcResult result = link(nodeId, certificateId);

        assertThat(status(result)).as(body(result)).isEqualTo(409);
        assertThat((String) read(result, "$.title")).isEqualTo("CertificateUnderReview");
        assertThat(queryString("SELECT count(*) FROM verification_cases")).isEqualTo("1");
    }

    // ---------- High risk ----------

    @Test
    @DisplayName("R4: a high-risk certificate is still Suspicious and cannot be linked, as before")
    void link_highRisk_returns409() throws Exception {
        int certificateId = uploadHighRisk();

        MvcResult result = link(nodeId(), certificateId);

        assertThat(status(result)).as(body(result)).isEqualTo(409);
        assertThat((String) read(result, "$.title")).isEqualTo("CertificateNotVerified");
        assertThat(queryString("SELECT count(*) FROM verification_cases")).isEqualTo("0");
    }
}
