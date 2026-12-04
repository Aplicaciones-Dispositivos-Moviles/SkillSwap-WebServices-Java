package com.innovify.skillswap.moderationdisputes.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerificationCase;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.CaseType;
import com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects.ReviewDecision;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerificationCaseRepository;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerifierProfileRepository;
import com.innovify.skillswap.iam.TestData;
import com.innovify.skillswap.iam.application.internal.outboundservices.TokenGenerator;
import com.innovify.skillswap.iam.domain.model.aggregates.User;
import com.innovify.skillswap.iam.domain.model.valueobjects.UserRole;
import com.innovify.skillswap.iam.domain.repositories.UserRepository;
import com.innovify.skillswap.reputation.domain.model.aggregates.VerifierReliability;
import com.innovify.skillswap.reputation.domain.repositories.VerifierReliabilityRepository;
import com.innovify.skillswap.reputation.domain.services.DefaultVerifierReliabilityCalculator;
import com.innovify.skillswap.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * R3 end to end: a student reports the decision of the verifier who resolved their case, which opens a dispute for a
 * Verificador senior, who dismisses it or sanctions the verifier (reliability minus 25). Real security, services and
 * PostgreSQL.
 */
class UserReportApiIntegrationTest extends PostgresIntegrationTest {

    private static final String CASES = "/api/v1/verification-cases";
    private static final String DISPUTES = "/api/v1/disputes";
    private static final String REPORT = "{\"reason\":\"The verifier did not look at my evidence.\"}";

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

    @Autowired
    private VerifierReliabilityRepository reliabilityRepository;

    private MockMvc mockMvc;
    private User ana;
    private User bob;
    private User carla;
    private String anaToken;
    private String bobToken;
    private String carlaToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        ana = userRepository.save(TestData.newUser("ana", "ana@upc.edu.pe", UserRole.STUDENT));
        bob = userRepository.save(TestData.newUser("bob", "bob@upc.edu.pe", UserRole.STUDENT));
        carla = userRepository.save(TestData.newUser("carla", "carla@upc.edu.pe", UserRole.STUDENT));
        anaToken = tokenGenerator.generateToken(ana);
        bobToken = tokenGenerator.generateToken(bob);
        carlaToken = tokenGenerator.generateToken(carla);
    }

    // ---------- Helpers ----------

    private MvcResult call(MockHttpServletRequestBuilder request, String token, String json) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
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

    /** A Verificador senior: Gold rank (100 resolved cases) and a reliability of 100. */
    private void makeSenior(User user) {
        profileRepository.save(new VerifierProfile(user.getId(), "networking-basics"));
        VerifierReliability reliability = new VerifierReliability(user.getId());
        var calculator = new DefaultVerifierReliabilityCalculator();
        for (int i = 0; i < 100; i++) {
            reliability.recordResolution(calculator);
        }
        reliabilityRepository.save(reliability);
    }

    /** A common verifier with one resolved case: reliability 100. */
    private void makeVerifier(User user) {
        profileRepository.save(new VerifierProfile(user.getId(), "networking-basics"));
        reliabilityRepository.save(new VerifierReliability(user.getId())
                .recordResolution(new DefaultVerifierReliabilityCalculator()));
    }

    /** A quiz case of Ana that Bob resolved with the decision. */
    private int caseResolvedByBob(ReviewDecision decision) {
        VerificationCase opened = new VerificationCase(77, ana.getId(), 5, "networking-basics", CaseType.QUIZ);
        opened.assignVerifier(bob.getId());
        opened.resolve(decision, "The answers about subnetting are wrong.");
        return caseRepository.save(opened).getId();
    }

    private int report(int caseId) throws Exception {
        MvcResult result = call(post(CASES + "/" + caseId + "/report"), anaToken, REPORT);
        assertThat(status(result)).as(body(result)).isEqualTo(201);
        return read(result, "$.id");
    }

    // ---------- Reporting a decision ----------

    @Test
    @DisplayName("R3: the student reports a resolved case and a senior gets the dispute against the verifier")
    void report_ofAResolvedCase_opensAUserReportForASenior() throws Exception {
        makeVerifier(bob);
        makeSenior(carla);
        int caseId = caseResolvedByBob(ReviewDecision.REJECTED);

        MvcResult result = call(post(CASES + "/" + caseId + "/report"), anaToken, REPORT);

        assertThat(status(result)).as(body(result)).isEqualTo(201);
        // The student gets only what they need: who judges the report stays hidden from them.
        Map<String, Object> created = JsonPath.read(body(result), "$");
        assertThat(created).containsOnlyKeys("id", "status", "verificationCaseId", "reason");
        assertThat((String) read(result, "$.status")).isEqualTo("Pending");
        assertThat((Integer) read(result, "$.verificationCaseId")).isEqualTo(caseId);
        assertThat((String) read(result, "$.reason")).isEqualTo("The verifier did not look at my evidence.");
        assertThat(queryString("SELECT source_type || '|' || source_reference_id || '|' || raised_by_user_id || '|'"
                + " || respondent_user_id || '|' || assigned_verifier_user_id || '|' || assigned_to_senior"
                + " || '|' || reported_decision || '|' || reported_notes || '|' || id FROM disputes"))
                .isEqualTo("UserReport|%d|%d|%d|%d|true|Rejected|The answers about subnetting are wrong.|%d"
                        .formatted(caseId, ana.getId(), bob.getId(), carla.getId(), (Integer) read(result, "$.id")));

        // The verifier sees the case as reported among the cases assigned to them.
        MvcResult assigned = call(get(CASES), bobToken, null);
        assertThat(status(assigned)).as(body(assigned)).isEqualTo(200);
        assertThat((List<Boolean>) read(assigned, "$[?(@.id==" + caseId + ")].reported")).containsExactly(true);

        MvcResult list = call(get(DISPUTES), carlaToken, null);
        assertThat(status(list)).isEqualTo(200);
        assertThat((String) read(list, "$[0].sourceType")).isEqualTo("UserReport");
        assertThat((Integer) read(list, "$[0].verificationCaseId")).isEqualTo(caseId);
        assertThat((Integer) read(list, "$[0].reportedVerifierUserId")).isEqualTo(bob.getId());
        assertThat((String) read(list, "$[0].reportedDecision")).isEqualTo("Rejected");
    }

    @Test
    @DisplayName("R2 + R3: a founder with a reliability of 90 or more is senior for a report, without the Gold rank")
    void report_goesToAFounderAsSenior_withoutTheGoldRank() throws Exception {
        makeVerifier(bob);
        makeVerifier(carla);
        execute("UPDATE verifier_profiles SET founder = true WHERE verifier_user_id = " + carla.getId());
        int caseId = caseResolvedByBob(ReviewDecision.REJECTED);

        MvcResult result = call(post(CASES + "/" + caseId + "/report"), anaToken, REPORT);

        assertThat(status(result)).as(body(result)).isEqualTo(201);
        assertThat(queryString("SELECT assigned_verifier_user_id || '|' || assigned_to_senior FROM disputes"))
                .isEqualTo(carla.getId() + "|true");
    }

    @Test
    @DisplayName("R3: only the student of the case can report it (403)")
    void report_byAnotherStudent_returns403() throws Exception {
        makeSenior(carla);
        int caseId = caseResolvedByBob(ReviewDecision.REJECTED);

        MvcResult result = call(post(CASES + "/" + caseId + "/report"), carlaToken, REPORT);

        assertThat(status(result)).isEqualTo(403);
        assertThat((String) read(result, "$.title")).isEqualTo("NotCaseOwner");
        assertThat(queryString("SELECT count(*) FROM disputes")).isEqualTo("0");
    }

    @Test
    @DisplayName("R3: a case that is not resolved cannot be reported (409)")
    void report_ofAnOpenCase_returns409() throws Exception {
        VerificationCase open = new VerificationCase(78, ana.getId(), 5, "networking-basics", CaseType.QUIZ);
        int caseId = caseRepository.save(open).getId();

        MvcResult result = call(post(CASES + "/" + caseId + "/report"), anaToken, REPORT);

        assertThat(status(result)).isEqualTo(409);
        assertThat((String) read(result, "$.title")).isEqualTo("CaseNotResolved");
        assertThat(queryString("SELECT count(*) FROM disputes")).isEqualTo("0");
        assertThat(queryString("SELECT reported_at FROM verification_cases")).isNull();
    }

    @Test
    @DisplayName("R3: a case can be reported once (409)")
    void report_twice_returns409() throws Exception {
        makeSenior(carla);
        int caseId = caseResolvedByBob(ReviewDecision.APPROVED);
        report(caseId);

        MvcResult result = call(post(CASES + "/" + caseId + "/report"), anaToken, REPORT);

        assertThat(status(result)).isEqualTo(409);
        assertThat((String) read(result, "$.title")).isEqualTo("CaseAlreadyReported");
        assertThat(queryString("SELECT count(*) FROM disputes")).isEqualTo("1");
    }

    @Test
    @DisplayName("R3: the reason is required and has at most 1000 characters (400); an unknown case is 404")
    void report_withoutAValidReason_returns400() throws Exception {
        int caseId = caseResolvedByBob(ReviewDecision.REJECTED);

        MvcResult empty = call(post(CASES + "/" + caseId + "/report"), anaToken, "{\"reason\":\"  \"}");
        MvcResult tooLong = call(post(CASES + "/" + caseId + "/report"), anaToken,
                "{\"reason\":\"" + "a".repeat(1001) + "\"}");
        MvcResult unknown = call(post(CASES + "/999/report"), anaToken, REPORT);

        assertThat(status(empty)).isEqualTo(400);
        assertThat((String) read(empty, "$.title")).isEqualTo("ReportReasonRequired");
        assertThat(status(tooLong)).isEqualTo(400);
        assertThat((String) read(tooLong, "$.title")).isEqualTo("ReportReasonTooLong");
        assertThat(status(unknown)).isEqualTo(404);
        assertThat((String) read(unknown, "$.title")).isEqualTo("CaseNotFound");
        assertThat(queryString("SELECT count(*) FROM disputes")).isEqualTo("0");
    }

    // ---------- Resolving the report ----------

    @Test
    @DisplayName("R3: Sanctioned applies one sanction to the reported verifier (reliability 100 -> 75)")
    void resolve_sanctioned_appliesASanctionToTheVerifier() throws Exception {
        makeVerifier(bob);
        makeSenior(carla);
        int disputeId = report(caseResolvedByBob(ReviewDecision.REJECTED));

        MvcResult result = call(patch(DISPUTES + "/" + disputeId + "/resolve"), carlaToken,
                "{\"outcome\":\"Sanctioned\",\"resolutionNotes\":\"The notes are offensive.\"}");

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.outcome")).isEqualTo("Sanctioned");
        assertThat((String) read(result, "$.status")).isEqualTo("Resolved");
        VerifierReliability reliability = reliabilityRepository.findByVerifierUserId(bob.getId()).orElseThrow();
        assertThat(reliability.getSanctionsCount()).isEqualTo(1);
        assertThat(reliability.getScore().value()).isEqualTo(75);
    }

    @Test
    @DisplayName("R3: when the sanction cannot be recorded the report stays pending, and resolving it again works")
    void resolve_sanctioned_whenTheSanctionFails_keepsTheReportPendingSoItCanBeRetried() throws Exception {
        makeVerifier(bob);
        makeSenior(carla);
        int disputeId = report(caseResolvedByBob(ReviewDecision.REJECTED));
        String sanction = "{\"outcome\":\"Sanctioned\",\"resolutionNotes\":\"The notes are offensive.\"}";

        MvcResult failed;
        // Reputation cannot save any sanction for a moment.
        execute("ALTER TABLE verifier_reliabilities ADD CONSTRAINT ck_test_no_sanctions CHECK (sanctions_count = 0)");
        try {
            failed = call(patch(DISPUTES + "/" + disputeId + "/resolve"), carlaToken, sanction);
        } finally {
            execute("ALTER TABLE verifier_reliabilities DROP CONSTRAINT ck_test_no_sanctions");
        }

        assertThat(status(failed)).as(body(failed)).isEqualTo(500);
        assertThat(queryString("SELECT status FROM disputes WHERE id = " + disputeId)).isEqualTo("Pending");
        assertThat(reliabilityRepository.findByVerifierUserId(bob.getId()).orElseThrow().getSanctionsCount())
                .isZero();

        MvcResult retried = call(patch(DISPUTES + "/" + disputeId + "/resolve"), carlaToken, sanction);

        assertThat(status(retried)).as(body(retried)).isEqualTo(200);
        VerifierReliability reliability = reliabilityRepository.findByVerifierUserId(bob.getId()).orElseThrow();
        assertThat(reliability.getSanctionsCount()).isEqualTo(1);
        assertThat(reliability.getScore().value()).isEqualTo(75);
        assertThat(queryString("SELECT rating FROM verifier_profiles WHERE verifier_user_id = " + bob.getId()))
                .startsWith("75");
    }

    @Test
    @DisplayName("R3: Dismissed closes the report without touching the verifier")
    void resolve_dismissed_leavesTheVerifierAsIs() throws Exception {
        makeVerifier(bob);
        makeSenior(carla);
        int disputeId = report(caseResolvedByBob(ReviewDecision.REJECTED));

        MvcResult result = call(patch(DISPUTES + "/" + disputeId + "/resolve"), carlaToken,
                "{\"outcome\":\"Dismissed\",\"resolutionNotes\":\"The decision follows the rubric.\"}");

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.outcome")).isEqualTo("Dismissed");
        VerifierReliability reliability = reliabilityRepository.findByVerifierUserId(bob.getId()).orElseThrow();
        assertThat(reliability.getSanctionsCount()).isZero();
        assertThat(reliability.getScore().value()).isEqualTo(100);
    }

    @Test
    @DisplayName("R3: a report is not upheld nor overturned, and needs the notes of the senior (400)")
    void resolve_withACertificateOutcomeOrWithoutNotes_returns400() throws Exception {
        makeVerifier(bob);
        makeSenior(carla);
        int disputeId = report(caseResolvedByBob(ReviewDecision.REJECTED));

        MvcResult upheld = call(patch(DISPUTES + "/" + disputeId + "/resolve"), carlaToken,
                "{\"outcome\":\"Upheld\",\"resolutionNotes\":\"Fine.\"}");
        MvcResult withoutNotes = call(patch(DISPUTES + "/" + disputeId + "/resolve"), carlaToken,
                "{\"outcome\":\"Sanctioned\",\"resolutionNotes\":\"\"}");

        assertThat(status(upheld)).isEqualTo(400);
        assertThat((String) read(upheld, "$.title")).isEqualTo("InvalidOutcome");
        assertThat(status(withoutNotes)).isEqualTo(400);
        assertThat((String) read(withoutNotes, "$.title")).isEqualTo("ResolutionNotesRequired");
        assertThat(reliabilityRepository.findByVerifierUserId(bob.getId()).orElseThrow().getSanctionsCount())
                .isZero();
    }
}
