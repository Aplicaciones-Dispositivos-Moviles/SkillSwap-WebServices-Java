package com.innovify.skillswap.assessmentpeerreview.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.innovify.skillswap.iam.TestData;
import com.innovify.skillswap.iam.application.internal.outboundservices.TokenGenerator;
import com.innovify.skillswap.iam.domain.model.aggregates.User;
import com.innovify.skillswap.iam.domain.model.valueobjects.UserRole;
import com.innovify.skillswap.iam.domain.repositories.UserRepository;
import com.innovify.skillswap.learningpathengine.application.acl.BlueprintView;
import com.innovify.skillswap.learningpathengine.application.acl.LearningPathContextFacade;
import com.innovify.skillswap.learningpathengine.application.fakes.FakeQuestionGenerationService;
import com.innovify.skillswap.learningpathengine.domain.services.QuestionGenerationService;
import com.innovify.skillswap.subscriptionbilling.application.commandservices.SubscriptionCommandService;
import com.innovify.skillswap.subscriptionbilling.application.fakes.FakePaymentGateway;
import com.innovify.skillswap.subscriptionbilling.domain.model.commands.CreateSubscriptionCommand;
import com.innovify.skillswap.subscriptionbilling.domain.services.PaymentGateway;
import com.innovify.skillswap.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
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
 * R7: attempts are unlimited, but after a failed attempt the student waits 24 h (free plan) or 4 h (monthly plan)
 * before the next assessment of that node. Real security, services and PostgreSQL.
 */
class QuizRetryWaitIntegrationTest extends PostgresIntegrationTest {

    private static final String ATTEMPTS = "/api/v1/assessment-attempts";
    private static final String GOAL = "quiero aprender a construir APIs REST con autenticación JWT";
    private static final String SKILL = "networking-basics";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenGenerator tokenGenerator;

    @Autowired
    private QuestionGenerationService questionGeneration;

    @Autowired
    private LearningPathContextFacade learningPath;

    @Autowired
    private SubscriptionCommandService subscriptions;

    @Autowired
    private PaymentGateway paymentGateway;

    private MockMvc mockMvc;
    private User ana;
    private String anaToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        FakeQuestionGenerationService generator = (FakeQuestionGenerationService) questionGeneration;
        generator.failWith(null);
        generator.returnQuestionCount(5);
        generator.requests().clear();
        ana = userRepository.save(TestData.newUser("ana", "ana@upc.edu.pe", UserRole.STUDENT));
        anaToken = tokenGenerator.generateToken(ana);
    }

    // ---------- Helpers ----------

    private MvcResult call(MockHttpServletRequestBuilder request, String json) throws Exception {
        request.header("Authorization", "Bearer " + anaToken);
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

    /** The node of the skill, declaring the goal the first time. */
    private int nodeId() throws Exception {
        MvcResult path = call(get("/api/v1/learning-paths/" + ana.getId()), null);
        if (status(path) == 404) {
            assertThat(status(call(post("/api/v1/learning-paths"), "{\"goal\":\"" + GOAL + "\"}"))).isEqualTo(201);
            path = call(get("/api/v1/learning-paths/" + ana.getId()), null);
        }
        List<Integer> nodeIds = read(path, "$.nodes[?(@.skillTag=='" + SKILL + "')].id");
        return nodeIds.get(0);
    }

    private MvcResult requestBlueprint() throws Exception {
        return call(post("/api/v1/path-nodes/" + nodeId() + "/assessment-blueprint"), null);
    }

    private BlueprintView newBlueprint() throws Exception {
        MvcResult blueprint = requestBlueprint();
        assertThat(status(blueprint)).as(body(blueprint)).isEqualTo(201);
        return learningPath.getBlueprint(read(blueprint, "$.id")).orElseThrow();
    }

    private MvcResult submit(BlueprintView blueprint, boolean pass) throws Exception {
        String answers = blueprint.questions().stream()
                .map(q -> String.valueOf(pass ? q.correctAnswer() : (q.correctAnswer() + 1) % 4))
                .collect(Collectors.joining(",", "[", "]"));
        return call(post(ATTEMPTS), "{\"blueprintId\":" + blueprint.blueprintId() + ",\"selectedAnswers\":"
                + answers + "}");
    }

    /** Fails the assessment of the node; the case it opens is resolved, so only the wait is left. */
    private Instant failOnce() throws Exception {
        MvcResult failed = submit(newBlueprint(), false);
        assertThat(status(failed)).as(body(failed)).isEqualTo(201);
        execute("UPDATE verification_cases SET status = 'Resolved', decision = 'Rejected', "
                + "rubric_notes = 'Wrong.', resolved_at = now()");
        return Instant.parse(queryString(
                "SELECT to_char(completed_at AT TIME ZONE 'UTC', 'YYYY-MM-DD\"T\"HH24:MI:SS.US\"Z\"') "
                        + "FROM assessment_attempts ORDER BY id DESC LIMIT 1"));
    }

    private static void assertRetryAt(MvcResult result, Instant failedAt, Duration wait) throws Exception {
        assertThat(status(result)).as(body(result)).isEqualTo(409);
        assertThat((String) read(result, "$.title")).isEqualTo("QuizRetryNotYetAllowed");
        // The message is read by the student: no raw placeholder, the time goes in the retryAt field.
        assertThat((String) read(result, "$.detail")).isNotBlank().doesNotContain("retryAt");
        Instant retryAt = Instant.parse(read(result, "$.retryAt"));
        assertThat(Duration.between(failedAt.plus(wait), retryAt).abs()).isLessThan(Duration.ofSeconds(1));
    }

    // ---------- Blueprint during the wait ----------

    @Test
    @DisplayName("R7: on the free plan a new assessment of the node waits 24 h after a failed attempt")
    void blueprint_within24hOfAFailedAttemptOnTheFreePlan_returns409WithRetryAt() throws Exception {
        Instant failedAt = failOnce();
        long blueprints = Long.parseLong(queryString("SELECT count(*) FROM assessment_blueprints"));

        MvcResult result = requestBlueprint();

        assertRetryAt(result, failedAt, Duration.ofHours(24));
        assertThat(queryString("SELECT count(*) FROM assessment_blueprints")).isEqualTo(String.valueOf(blueprints));
    }

    @Test
    @DisplayName("R7: on the monthly plan the wait is 4 h")
    void blueprint_within4hOfAFailedAttemptOnTheMonthlyPlan_returns409WithRetryAt() throws Exception {
        FakePaymentGateway gateway = (FakePaymentGateway) paymentGateway;
        gateway.reset();
        gateway.willAnswer(ana.getId(), FakePaymentGateway.active("GPA." + ana.getId()));
        assertThat(subscriptions.handle(new CreateSubscriptionCommand(ana.getId(), null)).isSuccess()).isTrue();
        Instant failedAt = failOnce();

        MvcResult result = requestBlueprint();

        assertRetryAt(result, failedAt, Duration.ofHours(4));
    }

    @Test
    @DisplayName("R7: once the wait is over the student gets a new assessment, as before")
    void blueprint_afterTheWait_returns201() throws Exception {
        failOnce();
        execute("UPDATE assessment_attempts SET completed_at = now() - interval '25 hours'");

        MvcResult result = requestBlueprint();

        assertThat(status(result)).as(body(result)).isEqualTo(201);
    }

    @Test
    @DisplayName("R7: a passed attempt imposes no wait (the node is completed instead)")
    void blueprint_withoutAFailedAttempt_returns201() throws Exception {
        MvcResult result = requestBlueprint();

        assertThat(status(result)).as(body(result)).isEqualTo(201);
    }

    // ---------- Attempt during the wait ----------

    @Test
    @DisplayName("R7: an attempt during the wait returns 409 with retryAt and records nothing")
    void attempt_withinTheWait_returns409WithRetryAt() throws Exception {
        failOnce();
        // The wait is over, the student gets a new assessment, and then the failed attempt is moved to just now.
        execute("UPDATE assessment_attempts SET completed_at = now() - interval '25 hours'");
        BlueprintView second = newBlueprint();
        execute("UPDATE assessment_attempts SET completed_at = now()");
        Instant failedAt = Instant.parse(queryString(
                "SELECT to_char(completed_at AT TIME ZONE 'UTC', 'YYYY-MM-DD\"T\"HH24:MI:SS.US\"Z\"') "
                        + "FROM assessment_attempts"));

        MvcResult result = submit(second, true);

        assertRetryAt(result, failedAt, Duration.ofHours(24));
        assertThat(queryString("SELECT count(*) FROM assessment_attempts")).isEqualTo("1");
    }
}
