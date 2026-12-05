package kr.sqldcoach.repo;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import kr.sqldcoach.domain.Attempt;
import kr.sqldcoach.domain.Exam;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttemptRepository extends JpaRepository<Attempt, Long> {

    List<Attempt> findByQuestionIdOrderByRoundNoAscStepAsc(Long questionId);

    List<Attempt> findByQuestionIdAndRoundNoOrderByStepAsc(Long questionId, int roundNo);

    List<Attempt> findByQuestionIdInOrderByRoundNoAscStepAsc(Collection<Long> questionIds);

    Optional<Attempt> findTopByQuestionTopicExamOrderByIdDesc(Exam exam);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Attempt a where a.id = :id")
    Optional<Attempt> findByIdForUpdate(@Param("id") Long id);

    /**
     * 답안 제출의 멱등성 지점. 답을 기다리던 행만 '채점 중'으로 바꾸므로,
     * 같은 답안을 여러 번 보내도 한 요청만 1을 돌려받고 나머지는 0을 받는다.
     */
    @Modifying(clearAutomatically = true)
    @Query("""
            update Attempt a
               set a.answer = :answer,
                   a.reason = :reason,
                   a.status = kr.sqldcoach.domain.AttemptStatus.GRADING,
                   a.gradingStartedAt = :now,
                   a.errorMessage = null
             where a.id = :id
               and a.status = kr.sqldcoach.domain.AttemptStatus.AWAITING
            """)
    int claimSubmit(@Param("id") Long id, @Param("answer") String answer,
                    @Param("reason") String reason, @Param("now") Instant now);

    /** 실패했거나 오래 멈춰 있는 채점만 다시 시작한다. */
    @Modifying(clearAutomatically = true)
    @Query("""
            update Attempt a
               set a.status = kr.sqldcoach.domain.AttemptStatus.GRADING,
                   a.gradingStartedAt = :now,
                   a.errorMessage = null
             where a.id = :id
               and (a.status = kr.sqldcoach.domain.AttemptStatus.FAILED
                    or (a.status = kr.sqldcoach.domain.AttemptStatus.GRADING
                        and a.gradingStartedAt < :staleBefore))
            """)
    int claimRetry(@Param("id") Long id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);

    @Modifying(clearAutomatically = true)
    @Query("""
            update Attempt a
               set a.status = kr.sqldcoach.domain.AttemptStatus.FAILED,
                   a.errorMessage = :message
             where a.id = :id
               and a.status = kr.sqldcoach.domain.AttemptStatus.GRADING
            """)
    int markFailed(@Param("id") Long id, @Param("message") String message);

    /** 주제별 정답률 집계용: 주제, 단계, 정답 여부별 채점 건수 */
    @Query("""
            select a.question.topic.id as topicId, a.step as step, a.correct as correct, count(a) as total
              from Attempt a
             where a.status = kr.sqldcoach.domain.AttemptStatus.GRADED
             group by a.question.topic.id, a.step, a.correct
            """)
    List<GradedCount> countGradedByTopic();

    interface GradedCount {
        Long getTopicId();

        int getStep();

        Boolean getCorrect();

        long getTotal();
    }
}
