package com.innovify.skillswap.assessmentpeerreview.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.innovify.skillswap.assessmentpeerreview.application.commandservices.FinalDemonstrationCommandService;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.VerifierProfile;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.FinalDemonstrationRepository;
import com.innovify.skillswap.assessmentpeerreview.infrastructure.scheduling.FinalDemonstrationExpiryScheduler;
import com.innovify.skillswap.assessmentpeerreview.domain.repositories.VerifierProfileRepository;
import com.innovify.skillswap.credentialverification.application.fakes.FakeFileStorageService;
import com.innovify.skillswap.credentialverification.application.internal.outboundservices.FileStorageService;
import com.innovify.skillswap.iam.TestData;
import com.innovify.skillswap.iam.application.internal.outboundservices.TokenGenerator;
import com.innovify.skillswap.iam.domain.model.aggregates.User;
import com.innovify.skillswap.iam.domain.model.valueobjects.UserRole;
import com.innovify.skillswap.iam.domain.repositories.UserRepository;
import com.innovify.skillswap.learningpathengine.application.acl.LearningPathContextFacade;
import com.innovify.skillswap.learningpathengine.domain.model.valueobjects.PathStatus;
import com.innovify.skillswap.learningpathengine.domain.repositories.LearningPathRepository;
import com.innovify.skillswap.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * US28 end to end: the student starts the final demonstration of a completed path, uploads the video before its
 * deadline or cancels it, and the verifier sees and reviews it. Real security, services and PostgreSQL.
 */
class FinalDemonstrationsIntegrationTest extends PostgresIntegrationTest {

    private static final String GOAL = "quiero aprender a construir APIs REST con autenticación JWT";
    private static final String SKILL = "networking-basics";
    private static final String DEMONSTRATIONS = "/api/v1/final-demonstrations";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenGenerator tokenGenerator;

    @Autowired
    private LearningPathContextFacade learningPath;

    @Autowired
    private LearningPathRepository paths;

    @Autowired
    private VerifierProfileRepository profiles;

    @Autowired
    private FileStorageService fileStorage;

    @Autowired
    private FinalDemonstrationRepository demonstrationRepository;

    @Autowired
    private FinalDemonstrationCommandService demonstrationCommands;

    private MockMvc mockMvc;
    private String anaToken;
    private String bobToken;
    private String carlaToken;
    private User ana;
    private User bob;
    private int carlaId;
    private int pathId;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        ana = userRepository.save(TestData.newUser("ana", "ana@upc.edu.pe", UserRole.STUDENT));
        bob = userRepository.save(TestData.newUser("bob", "bob@upc.edu.pe", UserRole.STUDENT));
        ((FakeFileStorageService) fileStorage).uploads().clear();
        ((FakeFileStorageService) fileStorage).deleted().clear();
        User carla = userRepository.save(TestData.newUser("carla", "carla@upc.edu.pe", UserRole.STUDENT));
        anaToken = tokenGenerator.generateToken(ana);
        bobToken = tokenGenerator.generateToken(bob);
        carlaToken = tokenGenerator.generateToken(carla);
        carlaId = carla.getId();

        MvcResult path = call(post("/api/v1/learning-paths"), anaToken, "{\"goal\":\"" + GOAL + "\"}");
        assertThat(status(path)).as(body(path)).isEqualTo(201);
        pathId = read(path, "$.id");
    }

    // ---------- Helpers ----------

    private MvcResult call(AbstractMockHttpServletRequestBuilder<?> request, String token, String json) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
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

    private static String title(MvcResult result) throws Exception {
        return read(result, "$.title");
    }

    /** Completes every node of the path, in as many passes as the prerequisites need. */
    private void completePath() {
        for (int pass = 0; pass < 20; pass++) {
            var path = paths.findById(pathId).orElseThrow();
            if (path.getStatus() == PathStatus.COMPLETED) {
                return;
            }
            path.getNodes().forEach(node -> learningPath.completeNode(node.getId()));
        }
        assertThat(paths.findById(pathId).orElseThrow().getStatus()).isEqualTo(PathStatus.COMPLETED);
    }

    private void enableBobAsVerifier() {
        profiles.save(new VerifierProfile(bob.getId(), SKILL));
    }

    private MvcResult start(String token, int learningPathId, String modality) throws Exception {
        String json = "{\"learningPathId\":" + learningPathId + ",\"modality\":"
                + (modality == null ? "null" : "\"" + modality + "\"") + "}";
        return call(post(DEMONSTRATIONS), token, json);
    }

    private int startOk() throws Exception {
        MvcResult result = start(anaToken, pathId, "AdvancedProject");
        assertThat(status(result)).as(body(result)).isEqualTo(201);
        return read(result, "$.id");
    }

    /** Moves the deadline of the demonstration to a minute ago, as if the time to upload the video had run out. */
    private void letTheDeadlinePass(int id) throws Exception {
        execute("UPDATE final_demonstrations SET started_at = now() - interval '4 days', "
                + "due_at = now() - interval '1 minute' WHERE id = " + id);
    }

    // ---------- Start ----------

    @Test
    void start_withoutToken_isUnauthorized() throws Exception {
        assertThat(status(start(null, pathId, "AdvancedProject"))).isEqualTo(401);
    }

    @Test
    void start_ofACompletedPath_assignsTheVerifierAndGivesTheDeadlineAndInstructions() throws Exception {
        completePath();
        enableBobAsVerifier();
        Instant before = Instant.now().minusSeconds(1);

        MvcResult result = start(anaToken, pathId, "SupervisedExam");

        assertThat(status(result)).as(body(result)).isEqualTo(201);
        assertThat(result.getResponse().getHeader("Location")).startsWith(DEMONSTRATIONS + "/");
        assertThat((Integer) read(result, "$.studentId")).isEqualTo(ana.getId());
        assertThat((Integer) read(result, "$.verifierUserId")).isEqualTo(bob.getId());
        assertThat((Integer) read(result, "$.learningPathId")).isEqualTo(pathId);
        assertThat((String) read(result, "$.skillTag")).isEqualTo(SKILL);
        assertThat((String) read(result, "$.modality")).isEqualTo("SupervisedExam");
        assertThat((String) read(result, "$.status")).isEqualTo("Scheduled");
        Instant startedAt = Instant.parse(read(result, "$.startedAt"));
        assertThat(startedAt).isAfter(before).isBeforeOrEqualTo(Instant.now());
        assertThat(Instant.parse(read(result, "$.dueAt"))).isEqualTo(startedAt.plus(Duration.ofHours(24)));
        assertThat((String) read(result, "$.instructions")).contains("networking basics").contains("24 hours");
        assertThat(body(result)).doesNotContain("scheduledAt");
    }

    @Test
    void start_anAdvancedProject_givesThreeDaysAndIsStoredWithItsDeadline() throws Exception {
        completePath();
        enableBobAsVerifier();

        MvcResult result = start(anaToken, pathId, "AdvancedProject");

        assertThat(status(result)).as(body(result)).isEqualTo(201);
        Instant startedAt = Instant.parse(read(result, "$.startedAt"));
        Instant dueAt = Instant.parse(read(result, "$.dueAt"));
        assertThat(dueAt).isEqualTo(startedAt.plus(Duration.ofDays(3)));
        int id = read(result, "$.id");
        assertThat(queryString("SELECT due_at = started_at + interval '3 days' FROM final_demonstrations "
                + "WHERE id = " + id)).isEqualTo("t");
        assertThat(queryString("SELECT scheduled_at FROM final_demonstrations WHERE id = " + id)).isNull();
    }

    @Test
    void start_inSpanish_givesTheInstructionsInSpanish() throws Exception {
        completePath();
        enableBobAsVerifier();

        MvcResult result = mockMvc.perform(post(DEMONSTRATIONS).header("Authorization", "Bearer " + anaToken)
                .header("Accept-Language", "es-419").contentType(MediaType.APPLICATION_JSON)
                .content("{\"learningPathId\":" + pathId + ",\"modality\":\"AdvancedProject\"}")).andReturn();

        assertThat(status(result)).as(body(result)).isEqualTo(201);
        assertThat((String) read(result, "$.instructions")).startsWith("Construye").contains("3 días");
    }

    @Test
    void start_ofAPathWithPendingNodes_isConflict() throws Exception {
        enableBobAsVerifier();

        MvcResult result = start(anaToken, pathId, "AdvancedProject");

        assertThat(status(result)).as(body(result)).isEqualTo(409);
        assertThat(title(result)).isEqualTo("PathNotCompleted");
    }

    @Test
    void start_withoutVerifiers_isConflict() throws Exception {
        completePath();

        MvcResult result = start(anaToken, pathId, "AdvancedProject");

        assertThat(status(result)).as(body(result)).isEqualTo(409);
        assertThat(title(result)).isEqualTo("NoVerifierAvailable");
    }

    @Test
    void start_withInvalidModality_isBadRequest() throws Exception {
        completePath();
        enableBobAsVerifier();

        MvcResult modality = start(anaToken, pathId, "Presential");
        MvcResult missingModality = start(anaToken, pathId, null);

        assertThat(status(modality)).isEqualTo(400);
        assertThat(title(modality)).isEqualTo("InvalidModality");
        assertThat(status(missingModality)).isEqualTo(400);
        assertThat(title(missingModality)).isEqualTo("InvalidModality");
    }

    @Test
    void start_ofAnotherStudentsOrUnknownPath_isForbiddenOrNotFound() throws Exception {
        completePath();
        enableBobAsVerifier();

        MvcResult notOwner = start(carlaToken, pathId, "AdvancedProject");
        MvcResult unknown = start(anaToken, 9999, "AdvancedProject");

        assertThat(status(notOwner)).isEqualTo(403);
        assertThat(title(notOwner)).isEqualTo("NotPathOwner");
        assertThat(status(unknown)).isEqualTo(404);
        assertThat(title(unknown)).isEqualTo("LearningPathNotFound");
    }

    @Test
    void start_twice_isConflictUntilTheFirstIsCancelled() throws Exception {
        completePath();
        enableBobAsVerifier();
        int first = startOk();

        MvcResult second = start(anaToken, pathId, "AdvancedProject");
        assertThat(status(second)).isEqualTo(409);
        assertThat(title(second)).isEqualTo("DemonstrationAlreadyActive");

        assertThat(status(call(patch(DEMONSTRATIONS + "/" + first + "/cancel"), anaToken, null))).isEqualTo(200);
        assertThat(status(start(anaToken, pathId, "AdvancedProject"))).isEqualTo(201);
    }

    // ---------- Deadline (R5) ----------

    @Test
    void read_afterTheDeadlineWithoutVideo_showsItExpired() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();
        letTheDeadlinePass(id);

        MvcResult byId = call(get(DEMONSTRATIONS + "/" + id), anaToken, null);
        MvcResult mine = call(get(DEMONSTRATIONS + "/me"), anaToken, null);

        assertThat((String) read(byId, "$.status")).isEqualTo("Expired");
        assertThat(JsonPath.<List<String>>read(body(mine), "$[*].status")).containsExactly("Expired");
    }

    @Test
    void scheduler_storesTheOverdueDemonstrationsAsExpiredAndLeavesTheOthers() throws Exception {
        completePath();
        enableBobAsVerifier();
        int overdue = startOk();
        letTheDeadlinePass(overdue);
        // Another demonstration, of another path, still on time.
        execute("INSERT INTO final_demonstrations (student_id, learning_path_id, skill_tag, verifier_user_id, "
                + "modality, started_at, due_at, instructions, status, created_at, updated_at) VALUES ("
                + carlaId + ", 9999, 'java', " + bob.getId() + ", 'SupervisedExam', now(), now() + interval '1 day', "
                + "'Solve it.', 'Scheduled', now(), now())");
        int onTime = Integer.parseInt(queryString("SELECT id FROM final_demonstrations WHERE learning_path_id = 9999"));

        new FinalDemonstrationExpiryScheduler(demonstrationRepository, demonstrationCommands)
                .expireOverdueDemonstrations();

        assertThat(queryString("SELECT status FROM final_demonstrations WHERE id = " + overdue)).isEqualTo("Expired");
        assertThat(queryString("SELECT status FROM final_demonstrations WHERE id = " + onTime)).isEqualTo("Scheduled");
    }

    @Test
    void uploadVideo_afterTheDeadline_isConflictAndExpiresIt() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();
        letTheDeadlinePass(id);

        MvcResult result = uploadVideo(anaToken, id, mp4(), "video/mp4");

        assertThat(status(result)).as(body(result)).isEqualTo(409);
        assertThat(title(result)).isEqualTo("DemonstrationDeadlinePassed");
        assertThat(queryString("SELECT status FROM final_demonstrations WHERE id = " + id)).isEqualTo("Expired");
        assertThat(((FakeFileStorageService) fileStorage).uploads()).isEmpty();
    }

    @Test
    void start_afterAnExpiredDemonstration_isAllowed() throws Exception {
        completePath();
        enableBobAsVerifier();
        int first = startOk();
        letTheDeadlinePass(first);

        MvcResult second = start(anaToken, pathId, "SupervisedExam");

        assertThat(status(second)).as(body(second)).isEqualTo(201);
        assertThat((Integer) read(second, "$.id")).isNotEqualTo(first);
        assertThat(queryString("SELECT status FROM final_demonstrations WHERE id = " + first)).isEqualTo("Expired");
    }

    @Test
    void reschedule_isNoLongerAvailable() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();

        MvcResult result = call(patch(DEMONSTRATIONS + "/" + id + "/reschedule"), anaToken,
                "{\"scheduledAt\":\"" + Instant.now().plus(Duration.ofDays(5)) + "\"}");

        assertThat(status(result)).isIn(404, 405);
        assertThat(queryString("SELECT status FROM final_demonstrations WHERE id = " + id)).isEqualTo("Scheduled");
    }

    // ---------- Read ----------

    @Test
    void getById_isForTheStudentAndTheVerifierOnly() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();

        assertThat(status(call(get(DEMONSTRATIONS + "/" + id), anaToken, null))).isEqualTo(200);
        assertThat(status(call(get(DEMONSTRATIONS + "/" + id), bobToken, null))).isEqualTo(200);
        MvcResult stranger = call(get(DEMONSTRATIONS + "/" + id), carlaToken, null);
        assertThat(status(stranger)).isEqualTo(403);
        assertThat(title(stranger)).isEqualTo("NotDemonstrationParticipant");
        MvcResult unknown = call(get(DEMONSTRATIONS + "/9999"), anaToken, null);
        assertThat(status(unknown)).isEqualTo(404);
        assertThat(title(unknown)).isEqualTo("DemonstrationNotFound");
    }

    @Test
    void getMineAndAssigned_listEachPartysDemonstrations() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();

        MvcResult mine = call(get(DEMONSTRATIONS + "/me"), anaToken, null);
        MvcResult assigned = call(get(DEMONSTRATIONS + "/assigned"), bobToken, null);
        MvcResult notAVerifier = call(get(DEMONSTRATIONS + "/assigned"), carlaToken, null);

        assertThat(status(mine)).isEqualTo(200);
        assertThat(JsonPath.<List<Integer>>read(body(mine), "$[*].id")).containsExactly(id);
        assertThat(JsonPath.<List<Integer>>read(body(assigned), "$[*].id")).containsExactly(id);
        assertThat(JsonPath.<List<Integer>>read(body(notAVerifier), "$[*].id")).isEmpty();
        assertThat(JsonPath.<List<Integer>>read(body(call(get(DEMONSTRATIONS + "/me"), bobToken, null)), "$[*].id"))
                .isEmpty();
    }

    // ---------- Cancel ----------

    @Test
    void cancel_thenChangingIt_isConflict() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();

        MvcResult cancelled = call(patch(DEMONSTRATIONS + "/" + id + "/cancel"), anaToken, null);
        MvcResult again = call(patch(DEMONSTRATIONS + "/" + id + "/cancel"), anaToken, null);

        assertThat(status(cancelled)).isEqualTo(200);
        assertThat((String) read(cancelled, "$.status")).isEqualTo("Cancelled");
        assertThat(status(again)).isEqualTo(409);
        assertThat(title(again)).isEqualTo("DemonstrationNotScheduled");
        assertThat(JsonPath.<List<Integer>>read(body(call(get(DEMONSTRATIONS + "/assigned"), bobToken, null)),
                "$[*].id")).isEmpty();
    }

    // ---------- Video and review (US29) ----------

    /** A few bytes that start like an MP4 file. */
    private static byte[] mp4() {
        byte[] content = new byte[256];
        content[3] = 24;
        content[4] = 'f';
        content[5] = 't';
        content[6] = 'y';
        content[7] = 'p';
        content[8] = 'i';
        content[9] = 's';
        content[10] = 'o';
        content[11] = 'm';
        return content;
    }

    private MvcResult uploadVideo(String token, int id, byte[] content, String contentType) throws Exception {
        return call(multipart(DEMONSTRATIONS + "/" + id + "/video")
                .file(new MockMultipartFile("file", "demo.mp4", contentType, content)), token, null);
    }

    private MvcResult review(String token, int id, String json) throws Exception {
        return call(patch(DEMONSTRATIONS + "/" + id + "/review"), token, json);
    }

    /** Ana has a completed path, Bob is her verifier, and the demonstration has its video. */
    private int demonstrationWithVideo() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();
        MvcResult uploaded = uploadVideo(anaToken, id, mp4(), "video/mp4");
        assertThat(status(uploaded)).as(body(uploaded)).isEqualTo(200);
        return id;
    }

    @Test
    void uploadVideo_storesItAndMarksTheDemonstration() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();

        MvcResult result = uploadVideo(anaToken, id, mp4(), "video/mp4");

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.status")).isEqualTo("VideoSubmitted");
        assertThat((Boolean) read(result, "$.hasVideo")).isTrue();
        assertThat((String) read(result, "$.videoContentType")).isEqualTo("video/mp4");
        assertThat(((FakeFileStorageService) fileStorage).uploads()).singleElement().satisfies(upload -> {
            assertThat(upload.key()).startsWith("demonstrations/" + id + "/");
            assertThat(upload.contentType()).isEqualTo("video/mp4");
        });
    }

    @Test
    void uploadVideo_withInvalidFileOrUser_isRejected() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();

        MvcResult notVideo = uploadVideo(anaToken, id, new byte[256], "video/mp4");
        MvcResult wrongType = uploadVideo(anaToken, id, mp4(), "video/webm");
        MvcResult noFile = call(multipart(DEMONSTRATIONS + "/" + id + "/video"), anaToken, null);
        MvcResult stranger = uploadVideo(carlaToken, id, mp4(), "video/mp4");
        MvcResult unknown = uploadVideo(anaToken, 9999, mp4(), "video/mp4");
        MvcResult withoutToken = uploadVideo(null, id, mp4(), "video/mp4");

        assertThat(status(notVideo)).isEqualTo(415);
        assertThat(title(notVideo)).isEqualTo("UnsupportedVideoType");
        assertThat(status(wrongType)).isEqualTo(415);
        assertThat(status(noFile)).isEqualTo(400);
        assertThat(title(noFile)).isEqualTo("VideoRequired");
        assertThat(status(stranger)).isEqualTo(403);
        assertThat(title(stranger)).isEqualTo("NotDemonstrationOwner");
        assertThat(status(unknown)).isEqualTo(404);
        assertThat(status(withoutToken)).isEqualTo(401);
        assertThat(((FakeFileStorageService) fileStorage).uploads()).isEmpty();
    }

    @Test
    void uploadVideo_ofACancelledDemonstration_isConflict() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();
        call(patch(DEMONSTRATIONS + "/" + id + "/cancel"), anaToken, null);

        MvcResult result = uploadVideo(anaToken, id, mp4(), "video/mp4");

        assertThat(status(result)).isEqualTo(409);
        assertThat(title(result)).isEqualTo("DemonstrationClosed");
    }

    @Test
    void uploadVideo_again_replacesTheFile() throws Exception {
        int id = demonstrationWithVideo();

        MvcResult second = uploadVideo(anaToken, id, mp4(), "video/mp4");

        assertThat(status(second)).isEqualTo(200);
        assertThat(((FakeFileStorageService) fileStorage).uploads()).hasSize(2);
        assertThat(((FakeFileStorageService) fileStorage).deleted()).hasSize(1);
    }

    @Test
    void getVideo_givesATemporaryLinkToTheStudentAndTheVerifierOnly() throws Exception {
        int id = demonstrationWithVideo();

        MvcResult student = call(get(DEMONSTRATIONS + "/" + id + "/video"), anaToken, null);
        MvcResult verifier = call(get(DEMONSTRATIONS + "/" + id + "/video"), bobToken, null);
        MvcResult stranger = call(get(DEMONSTRATIONS + "/" + id + "/video"), carlaToken, null);

        assertThat(status(student)).as(body(student)).isEqualTo(200);
        assertThat((String) read(student, "$.url")).startsWith("https://files.test/").contains("demonstrations/" + id);
        assertThat((String) read(student, "$.contentType")).isEqualTo("video/mp4");
        assertThat(Instant.parse(read(student, "$.expiresAt"))).isAfter(Instant.now());
        assertThat(status(verifier)).isEqualTo(200);
        assertThat(status(stranger)).isEqualTo(403);
        assertThat(title(stranger)).isEqualTo("NotDemonstrationParticipant");
    }

    @Test
    void getVideo_withoutVideo_orUnknown_isNotFound() throws Exception {
        completePath();
        enableBobAsVerifier();
        int id = startOk();

        MvcResult noVideo = call(get(DEMONSTRATIONS + "/" + id + "/video"), anaToken, null);
        MvcResult unknown = call(get(DEMONSTRATIONS + "/9999/video"), anaToken, null);

        assertThat(status(noVideo)).isEqualTo(404);
        assertThat(title(noVideo)).isEqualTo("VideoNotFound");
        assertThat(status(unknown)).isEqualTo(404);
        assertThat(title(unknown)).isEqualTo("DemonstrationNotFound");
    }

    @Test
    void review_approvesWithThePassingScore() throws Exception {
        int id = demonstrationWithVideo();

        MvcResult result = review(bobToken, id, "{\"score\":85,\"feedback\":\"Well explained.\"}");

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.status")).isEqualTo("Approved");
        assertThat((Integer) read(result, "$.score")).isEqualTo(85);
        assertThat((String) read(result, "$.feedback")).isEqualTo("Well explained.");
        assertThat((String) read(result, "$.reviewedAt")).isNotBlank();

        MvcResult again = start(anaToken, pathId, "AdvancedProject");
        assertThat(status(again)).isEqualTo(409);
        assertThat(title(again)).isEqualTo("DemonstrationAlreadyActive");
    }

    @Test
    void review_approved_enablesTheStudentAsVerifierOfEverySkillOfThePath() throws Exception {
        int id = demonstrationWithVideo();
        List<String> pathSkills = learningPath.getPathCompletion(pathId).orElseThrow().skillTags();
        assertThat(status(call(get("/api/v1/verifier-profiles/me"), anaToken, null))).isEqualTo(404);

        assertThat(status(review(bobToken, id, "{\"score\":70}"))).isEqualTo(200);

        MvcResult profile = call(get("/api/v1/verifier-profiles/me"), anaToken, null);
        assertThat(status(profile)).as(body(profile)).isEqualTo(200);
        assertThat((Integer) read(profile, "$.verifierUserId")).isEqualTo(ana.getId());
        assertThat(JsonPath.<List<String>>read(body(profile), "$.skillTags"))
                .containsExactlyInAnyOrderElementsOf(pathSkills);
        assertThat((Boolean) read(profile, "$.available")).isTrue();
        assertThat((Boolean) read(profile, "$.verified")).isTrue();
    }

    @Test
    void review_rejectsAndLetsTheStudentStartAgain() throws Exception {
        int id = demonstrationWithVideo();

        MvcResult result = review(bobToken, id, "{\"score\":50,\"feedback\":\"The tests are missing.\"}");

        assertThat(status(result)).as(body(result)).isEqualTo(200);
        assertThat((String) read(result, "$.status")).isEqualTo("Rejected");
        assertThat(status(start(anaToken, pathId, "SupervisedExam"))).isEqualTo(201);
        assertThat(status(call(get("/api/v1/verifier-profiles/me"), anaToken, null))).isEqualTo(404);
    }

    @Test
    void review_withInvalidDataOrUser_isRejected() throws Exception {
        int id = demonstrationWithVideo();

        MvcResult missingScore = review(bobToken, id, "{\"feedback\":\"x\"}");
        MvcResult outOfRange = review(bobToken, id, "{\"score\":120}");
        MvcResult rejectionWithoutFeedback = review(bobToken, id, "{\"score\":30}");
        MvcResult student = review(anaToken, id, "{\"score\":90}");
        MvcResult stranger = review(carlaToken, id, "{\"score\":90}");
        MvcResult unknown = review(bobToken, 9999, "{\"score\":90}");

        assertThat(status(missingScore)).isEqualTo(400);
        assertThat(title(missingScore)).isEqualTo("InvalidDemonstrationScore");
        assertThat(status(outOfRange)).isEqualTo(400);
        assertThat(status(rejectionWithoutFeedback)).isEqualTo(400);
        assertThat(title(rejectionWithoutFeedback)).isEqualTo("DemonstrationFeedbackRequired");
        assertThat(status(student)).isEqualTo(403);
        assertThat(title(student)).isEqualTo("NotDemonstrationVerifier");
        assertThat(status(stranger)).isEqualTo(403);
        assertThat(status(unknown)).isEqualTo(404);
    }

    @Test
    void review_beforeTheVideo_isConflict() throws Exception {
        completePath();
        enableBobAsVerifier();
        int withoutVideo = startOk();

        MvcResult early = review(bobToken, withoutVideo, "{\"score\":90}");

        assertThat(status(early)).isEqualTo(409);
        assertThat(title(early)).isEqualTo("VideoNotSubmitted");

        assertThat(status(call(patch(DEMONSTRATIONS + "/" + withoutVideo + "/cancel"), anaToken, null))).isEqualTo(200);
        assertThat(status(start(anaToken, pathId, "AdvancedProject"))).isEqualTo(201);
    }

    @Test
    void review_twice_isConflict() throws Exception {
        int id = demonstrationWithVideo();
        review(bobToken, id, "{\"score\":90}");

        MvcResult again = review(bobToken, id, "{\"score\":10,\"feedback\":\"Changed my mind.\"}");

        assertThat(status(again)).isEqualTo(409);
        assertThat(title(again)).isEqualTo("DemonstrationAlreadyReviewed");
        MvcResult upload = uploadVideo(anaToken, id, mp4(), "video/mp4");
        assertThat(status(upload)).isEqualTo(409);
        assertThat(title(upload)).isEqualTo("DemonstrationClosed");
    }

    @Test
    void cancel_afterTheVideo_isConflict() throws Exception {
        int id = demonstrationWithVideo();

        MvcResult result = call(patch(DEMONSTRATIONS + "/" + id + "/cancel"), anaToken, null);

        assertThat(status(result)).isEqualTo(409);
        assertThat(title(result)).isEqualTo("DemonstrationNotScheduled");
    }
}
