package kr.sqldcoach.repo;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.Question;
import kr.sqldcoach.domain.QuestionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    Optional<Question> findByRequestKey(String requestKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Question q where q.id = :id")
    Optional<Question> findByIdForUpdate(@Param("id") Long id);

    List<Question> findTop8ByTopicIdAndStatusOrderByIdDesc(Long topicId, QuestionStatus status);

    List<Question> findTop5ByTopicIdAndStatusOrderByIdDesc(Long topicId, QuestionStatus status);

    /** 실패했거나 오래 멈춰 있는 출제만 다시 시작한다. 동시에 눌러도 한 요청만 1을 돌려받는다. */
    @Modifying(clearAutomatically = true)
    @Query("""
            update Question q
               set q.status = kr.sqldcoach.domain.QuestionStatus.GENERATING,
                   q.generationStartedAt = :now,
                   q.errorMessage = null
             where q.id = :id
               and (q.status = kr.sqldcoach.domain.QuestionStatus.FAILED
                    or (q.status = kr.sqldcoach.domain.QuestionStatus.GENERATING
                        and q.generationStartedAt < :staleBefore))
            """)
    int claimRetry(@Param("id") Long id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);

    @Modifying(clearAutomatically = true)
    @Query("""
            update Question q
               set q.status = kr.sqldcoach.domain.QuestionStatus.FAILED,
                   q.errorMessage = :message
             where q.id = :id
               and q.status = kr.sqldcoach.domain.QuestionStatus.GENERATING
            """)
    int markFailed(@Param("id") Long id, @Param("message") String message);

    /** 한 번이라도 틀린 답변이 있는 문제 = 오답노트 대상 */
    @Query("""
            select q from Question q
             where q.topic.exam = :exam
               and (:topicId is null or q.topic.id = :topicId)
               and exists (select 1 from Attempt a
                            where a.question = q
                              and a.status = kr.sqldcoach.domain.AttemptStatus.GRADED
                              and a.correct = false)
             order by q.id desc
            """)
    List<Question> findWrongNotes(@Param("exam") Exam exam, @Param("topicId") Long topicId);
}
