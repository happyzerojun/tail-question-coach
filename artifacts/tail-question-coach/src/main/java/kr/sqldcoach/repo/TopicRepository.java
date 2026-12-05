package kr.sqldcoach.repo;

import java.util.List;
import kr.sqldcoach.domain.Topic;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TopicRepository extends JpaRepository<Topic, Long> {

    List<Topic> findAllByOrderBySubjectAscSortOrderAsc();
}
