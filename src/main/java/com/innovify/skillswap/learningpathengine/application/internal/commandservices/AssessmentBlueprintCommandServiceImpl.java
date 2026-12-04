package com.innovify.skillswap.learningpathengine.application.internal.commandservices;

import java.time.Instant;
import com.innovify.skillswap.assessmentpeerreview.application.acl.QuizRetryContextFacade;
import com.innovify.skillswap.learningpathengine.application.commandservices.AssessmentBlueprintCommandService;
import com.innovify.skillswap.learningpathengine.domain.model.LearningPathError;
import com.innovify.skillswap.learningpathengine.domain.model.aggregates.AssessmentBlueprint;
import com.innovify.skillswap.learningpathengine.domain.model.aggregates.LearningPath;
import com.innovify.skillswap.learningpathengine.domain.model.commands.GenerateAssessmentBlueprintCommand;
import com.innovify.skillswap.learningpathengine.domain.model.entities.PathNode;
import com.innovify.skillswap.learningpathengine.domain.model.entities.Question;
import com.innovify.skillswap.learningpathengine.domain.model.valueobjects.NodeStatus;
import com.innovify.skillswap.learningpathengine.domain.repositories.AssessmentBlueprintRepository;
import com.innovify.skillswap.learningpathengine.domain.repositories.LearningPathRepository;
import com.innovify.skillswap.learningpathengine.domain.services.QuestionGenerationService;
import com.innovify.skillswap.shared.application.Result;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Assessment blueprint command service.
 *
 * <p>Like the other command services it is not {@code @Transactional}. The only transactional step is the
 * final one, which must save the blueprint and point the node to it as a unit; it runs in the given
 * {@link TransactionOperations}. Generating the questions (a slow call to an external provider) stays outside
 * of any transaction.
 *
 * <p>A new attempt on a node never repeats a question of its previous attempts (US17): the previous questions
 * are sent to the generator as exclusions and the answer is checked, comparing the texts without case, accents or
 * punctuation. When the provider still repeats some, the fresh questions are kept and the rest are asked again,
 * up to {@value #MAX_GENERATION_ATTEMPTS} requests in total; if there are still not enough fresh questions the
 * generation fails like any other provider failure (503, the node unchanged).
 */
@Service
public class AssessmentBlueprintCommandServiceImpl implements AssessmentBlueprintCommandService {

    private static final Logger log = LoggerFactory.getLogger(AssessmentBlueprintCommandServiceImpl.class);

    /** Requests to the generator for one blueprint when it repeats questions of the previous attempts. */
    static final int MAX_GENERATION_ATTEMPTS = 2;

    private final LearningPathRepository learningPathRepository;
    private final AssessmentBlueprintRepository blueprintRepository;
    private final QuestionGenerationService questionGenerationService;
    private final TransactionOperations transactions;
    private final LearningPathFailures failures;
    private final boolean requireLinkedCertificate;
    private final QuizRetryContextFacade quizRetry;

    /**
     * @param requireLinkedCertificate whether a node needs a linked certificate before its assessment can be
     *                                 generated (learning-path.assessment.require-linked-certificate, false by
     *                                 default)
     */
    public AssessmentBlueprintCommandServiceImpl(LearningPathRepository learningPathRepository,
                                                 AssessmentBlueprintRepository blueprintRepository,
                                                 QuestionGenerationService questionGenerationService,
                                                 TransactionOperations transactions,
                                                 MessageSource messageSource,
                                                 @Value("${learning-path.assessment.require-linked-certificate:false}")
                                                 boolean requireLinkedCertificate,
                                                 QuizRetryContextFacade quizRetry) {
        this.learningPathRepository = learningPathRepository;
        this.blueprintRepository = blueprintRepository;
        this.questionGenerationService = questionGenerationService;
        this.transactions = transactions;
        this.failures = new LearningPathFailures(messageSource);
        this.requireLinkedCertificate = requireLinkedCertificate;
        this.quizRetry = quizRetry;
    }

    @Override
    public Result<AssessmentBlueprint> handle(GenerateAssessmentBlueprintCommand command) {
        try {
            Optional<LearningPath> found = learningPathRepository.findByNodeId(command.pathNodeId());
            if (found.isEmpty()) {
                return failures.failure(LearningPathError.NODE_NOT_FOUND);
            }
            LearningPath path = found.get();

            // Only the owner of the path can request (and therefore see) the questions of a node.
            if (path.getStudentId() != command.studentId()) {
                return failures.failure(LearningPathError.NOT_PATH_OWNER);
            }

            // A paused path keeps its progress but accepts no new assessment until it is resumed.
            if (path.isPaused()) {
                return failures.failure(LearningPathError.PATH_PAUSED);
            }

            PathNode node = path.getNode(command.pathNodeId()).orElseThrow();
            if (node.getStatus() == NodeStatus.COMPLETED) {
                return failures.failure(LearningPathError.NODE_ALREADY_COMPLETED);
            }
            if (node.getStatus() == NodeStatus.LOCKED) {
                return failures.failure(LearningPathError.NODE_LOCKED,
                        Map.of("pendingPrerequisites", path.pendingPrerequisitesOf(node.getId())));
            }

            // Optional rule (US15/US17): the assessment demonstrates the skill of a certificate linked to the node.
            if (requireLinkedCertificate && node.getLinkedCertificateId() == null) {
                return failures.failure(LearningPathError.CERTIFICATE_REQUIRED);
            }

            // R7: after a failed attempt the student waits (24 h free plan, 4 h monthly) before a new assessment.
            Optional<Instant> retryAt = quizRetry.retryAt(command.studentId(), node.getId());
            if (retryAt.isPresent()) {
                return failures.failure(LearningPathError.QUIZ_RETRY_NOT_YET_ALLOWED,
                        Map.of("retryAt", retryAt.get().toString()));
            }

            AssessmentBlueprint blueprint;
            try {
                List<String> previousQuestions = blueprintRepository.findQuestionTextsByPathNodeId(node.getId());
                List<Question> questions = generateFreshQuestions(node.getSkillTag(), previousQuestions);
                blueprint = new AssessmentBlueprint(node.getId(), node.getSkillTag(), questions);
            } catch (RuntimeException exception) {
                // Provider failure, or output that does not meet the contract (a DomainException).
                log.error("Could not generate the assessment of node {} ({})", node.getId(), node.getSkillTag(),
                        exception);
                return failures.failure(LearningPathError.QUESTION_GENERATION_FAILED);
            }

            // Older blueprints of the node are kept as history; the node points to the latest one.
            AssessmentBlueprint saved = transactions.execute(status -> {
                AssessmentBlueprint stored = blueprintRepository.save(blueprint);
                path.attachBlueprint(node.getId(), stored.getId());
                learningPathRepository.save(path);
                return stored;
            });

            return Result.success(saved);
        } catch (RuntimeException exception) {
            log.error("Could not register the assessment of node {}", command.pathNodeId(), exception);
            return failures.failure(LearningPathFailures.toError(exception));
        }
    }

    /**
     * Questions that repeat none of the previous ones (nor each other). A generator answer with the wrong number
     * of questions breaks its contract and fails at once; repeated questions are replaced by asking again.
     *
     * @throws IllegalStateException when the generator keeps repeating questions
     */
    private List<Question> generateFreshQuestions(String skillTag, List<String> previousQuestions) {
        Set<String> asked = new HashSet<>();
        previousQuestions.forEach(text -> asked.add(Question.comparableText(text)));

        List<Question> fresh = new ArrayList<>();
        List<String> excluded = new ArrayList<>(previousQuestions);
        for (int attempt = 1; attempt <= MAX_GENERATION_ATTEMPTS; attempt++) {
            List<Question> generated = questionGenerationService.generateQuestions(skillTag, List.copyOf(excluded));
            if (generated == null || generated.size() != AssessmentBlueprint.QUESTION_COUNT) {
                throw new IllegalStateException("The generator returned %d questions instead of %d.".formatted(
                        generated == null ? 0 : generated.size(), AssessmentBlueprint.QUESTION_COUNT));
            }

            for (Question question : generated) {
                if (fresh.size() < AssessmentBlueprint.QUESTION_COUNT && asked.add(question.comparableText())) {
                    fresh.add(question);
                    // The kept questions are excluded too, so the next request does not repeat them either.
                    excluded.add(0, question.getQuestionString());
                }
            }
            if (fresh.size() == AssessmentBlueprint.QUESTION_COUNT) {
                return List.copyOf(fresh);
            }
            log.warn("The generator repeated {} questions of {} (request {} of {})",
                    AssessmentBlueprint.QUESTION_COUNT - fresh.size(), skillTag, attempt, MAX_GENERATION_ATTEMPTS);
        }
        throw new IllegalStateException("The generator kept repeating the questions of the previous attempts.");
    }
}
