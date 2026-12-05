package kr.sqldcoach.repo;

import java.util.List;
import java.util.Optional;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.Topic;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TopicRepository extends JpaRepository<Topic, Long> {

    List<Topic> findByExamOrderBySubjectAscSortOrderAsc(Exam exam);

    Optional<Topic> findByExamAndName(Exam exam, String name);
}
