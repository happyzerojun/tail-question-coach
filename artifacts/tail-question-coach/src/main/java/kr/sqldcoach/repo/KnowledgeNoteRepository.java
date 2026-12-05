package kr.sqldcoach.repo;

import java.util.List;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.KnowledgeNote;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeNoteRepository extends JpaRepository<KnowledgeNote, Long> {

    List<KnowledgeNote> findByTopicExamOrderByTopicSubjectAscTopicSortOrderAscIdAsc(Exam exam);

    boolean existsByTopicIdAndTitle(Long topicId, String title);
}
