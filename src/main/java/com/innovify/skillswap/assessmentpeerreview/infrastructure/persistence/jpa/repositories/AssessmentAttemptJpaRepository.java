package com.innovify.skillswap.assessmentpeerreview.infrastructure.persistence.jpa.repositories;
import com.innovify.skillswap.assessmentpeerreview.domain.model.aggregates.AssessmentAttempt;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data access to the "assessment_attempts" table. Only {@link AssessmentAttemptRepositoryAdapter} uses it. */
public interface AssessmentAttemptJpaRepository extends JpaRepository<AssessmentAttempt, Integer> {

    Optional<AssessmentAttempt> findByBlueprintId(int blueprintId);

    List<AssessmentAttempt> findByCompletedAtGreaterThanEqualAndCompletedAtLessThan(Instant from, Instant to);

    List<AssessmentAttempt> findByPassedTrueAndStudentIdNotOrderByCompletedAtDescIdDesc(int studentId,
                                                                                       Pageable pageable);

    List<AssessmentAttempt> findByPassedTrueAndStudentIdNotAndSkillTagOrderByCompletedAtDescIdDesc(
            int studentId, String skillTag, Pageable pageable);

    /** The latest failed attempt of the student on the node, through the blueprint it answered. */
    @Query(value = "SELECT a.* FROM assessment_attempts a "
            + "JOIN assessment_blueprints b ON b.id = a.blueprint_id "
            + "WHERE a.student_id = :studentId AND b.path_node_id = :pathNodeId AND a.passed = false "
            + "ORDER BY a.completed_at DESC, a.id DESC LIMIT 1",
            nativeQuery = true)
    Optional<AssessmentAttempt> findLatestFailed(@Param("studentId") int studentId, @Param("pathNodeId") int pathNodeId);
}
