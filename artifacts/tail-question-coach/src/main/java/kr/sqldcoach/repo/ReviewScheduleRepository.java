package kr.sqldcoach.repo;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.ReviewSchedule;
import kr.sqldcoach.domain.ReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewScheduleRepository extends JpaRepository<ReviewSchedule, Long> {

    List<ReviewSchedule> findByQuestionIdAndStatus(Long questionId, ReviewStatus status);

    List<ReviewSchedule> findByQuestionIdInAndStatus(Collection<Long> questionIds, ReviewStatus status);

    List<ReviewSchedule> findByStatusAndDueDateLessThanEqualAndQuestionTopicExamOrderByDueDateAscIdAsc(
            ReviewStatus status, LocalDate date, Exam exam);

    List<ReviewSchedule> findByStatusAndDueDateGreaterThanAndQuestionTopicExamOrderByDueDateAscIdAsc(
            ReviewStatus status, LocalDate date, Exam exam);

    long countByStatusAndDueDateLessThanEqualAndQuestionTopicExam(ReviewStatus status, LocalDate date, Exam exam);
}
