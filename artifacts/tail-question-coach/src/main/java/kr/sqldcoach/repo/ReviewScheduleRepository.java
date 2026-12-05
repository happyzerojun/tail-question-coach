package kr.sqldcoach.repo;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import kr.sqldcoach.domain.ReviewSchedule;
import kr.sqldcoach.domain.ReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewScheduleRepository extends JpaRepository<ReviewSchedule, Long> {

    List<ReviewSchedule> findByQuestionIdAndStatus(Long questionId, ReviewStatus status);

    List<ReviewSchedule> findByQuestionIdInAndStatus(Collection<Long> questionIds, ReviewStatus status);

    List<ReviewSchedule> findByStatusAndDueDateLessThanEqualOrderByDueDateAscIdAsc(ReviewStatus status, LocalDate date);

    List<ReviewSchedule> findByStatusAndDueDateGreaterThanOrderByDueDateAscIdAsc(ReviewStatus status, LocalDate date);

    long countByStatusAndDueDateLessThanEqual(ReviewStatus status, LocalDate date);
}
