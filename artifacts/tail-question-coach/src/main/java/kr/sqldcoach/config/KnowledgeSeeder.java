package kr.sqldcoach.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.Topic;
import kr.sqldcoach.rag.KnowledgeService;
import kr.sqldcoach.repo.KnowledgeNoteRepository;
import kr.sqldcoach.repo.TopicRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 기본 개념 노트(knowledge/notes.txt)를 넣는다. 같은 주제에 같은 제목의 노트가 이미 있으면 건드리지 않으므로,
 * 관리 화면에서 고친 내용은 재시작해도 유지된다.
 *
 * 파일 형식: "@ 시험 | 주제 | 노트 제목" 줄 다음에 본문. 문단은 빈 줄로 구분한다.
 */
@Component
@Order(2)
public class KnowledgeSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeSeeder.class);

    private record Seed(Exam exam, String topicName, String title, String content) {
    }

    private final TopicRepository topics;
    private final KnowledgeNoteRepository notes;
    private final KnowledgeService knowledge;

    public KnowledgeSeeder(TopicRepository topics, KnowledgeNoteRepository notes, KnowledgeService knowledge) {
        this.topics = topics;
        this.notes = notes;
        this.knowledge = knowledge;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        int added = 0;
        for (Seed seed : load()) {
            Topic topic = topics.findByExamAndName(seed.exam(), seed.topicName()).orElse(null);
            if (topic == null) {
                log.warn("기본 노트의 주제를 찾을 수 없습니다: {} / {}", seed.exam(), seed.topicName());
                continue;
            }
            if (!notes.existsByTopicIdAndTitle(topic.getId(), seed.title())) {
                knowledge.save(null, topic.getId(), seed.title(), seed.content());
                added++;
            }
        }
        if (added > 0) {
            log.info("기본 개념 노트 {}개를 추가하고 색인했습니다.", added);
        }
    }

    private static List<Seed> load() throws IOException {
        String text = new ClassPathResource("knowledge/notes.txt").getContentAsString(StandardCharsets.UTF_8);
        List<Seed> seeds = new ArrayList<>();
        for (String block : text.split("(?m)^@ ")) {
            if (block.isBlank()) {
                continue;
            }
            int lineEnd = block.indexOf('\n');
            String[] head = block.substring(0, lineEnd).split("\\|");
            seeds.add(new Seed(Exam.valueOf(head[0].trim()), head[1].trim(), head[2].trim(),
                    block.substring(lineEnd + 1).strip()));
        }
        return seeds;
    }
}
