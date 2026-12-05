package kr.sqldcoach.rag;

import java.time.Clock;
import java.util.List;
import java.util.NoSuchElementException;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.KnowledgeNote;
import kr.sqldcoach.domain.Topic;
import kr.sqldcoach.repo.KnowledgeNoteRepository;
import kr.sqldcoach.repo.TopicRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 개념 노트 저장과 색인. 클래스에 @Transactional이 없고, DB 작업만 짧은 트랜잭션으로 감싼다.
 *
 * 색인 순서: (1) 노트 내용을 읽어 조각으로 나눈다 → (2) 트랜잭션 없이 임베딩을 호출한다 →
 * (3) 짧은 트랜잭션에서 조각을 통째로 바꾼다. (2) 동안 노트가 또 수정됐으면 (3)을 건너뛴다.
 */
@Service
public class KnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeService.class);
    private static final int MAX_CONTENT = 6000;

    private final KnowledgeNoteRepository notes;
    private final TopicRepository topics;
    private final ChunkStore chunks;
    private final EmbeddingClient embeddings;
    private final TransactionTemplate tx;
    private final Clock clock;

    public KnowledgeService(KnowledgeNoteRepository notes, TopicRepository topics, ChunkStore chunks,
                            EmbeddingClient embeddings, TransactionTemplate tx, Clock clock) {
        this.notes = notes;
        this.topics = topics;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.tx = tx;
        this.clock = clock;
    }

    private record Snapshot(long noteId, int revision, long topicId, Exam exam, String topicName,
                            String title, String content) {
    }

    public List<KnowledgeNote> notes(Exam exam) {
        return notes.findByTopicExamOrderByTopicSubjectAscTopicSortOrderAscIdAsc(exam);
    }

    public KnowledgeNote get(Long id) {
        return notes.findById(id).orElseThrow(() -> new NoSuchElementException("노트를 찾을 수 없습니다."));
    }

    /** 노트를 추가하거나 고치고, 이어서 다시 색인한다. */
    public Long save(Long id, Long topicId, String rawTitle, String rawContent) {
        String title = rawTitle == null ? "" : rawTitle.strip();
        String content = rawContent == null ? "" : rawContent.strip();
        if (title.isEmpty() || title.length() > 200) {
            throw new IllegalArgumentException("제목을 200자 이내로 적어 주세요.");
        }
        if (content.isEmpty() || content.length() > MAX_CONTENT) {
            throw new IllegalArgumentException("내용을 " + MAX_CONTENT + "자 이내로 적어 주세요.");
        }
        Long noteId = tx.execute(status -> {
            Topic topic = topics.findById(topicId)
                    .orElseThrow(() -> new IllegalArgumentException("주제를 골라 주세요."));
            if (id == null) {
                return notes.save(new KnowledgeNote(topic, title, content, clock.instant())).getId();
            }
            get(id).edit(topic, title, content, clock.instant());
            return id;
        });
        index(noteId);
        return noteId;
    }

    public void delete(Long id) {
        // 조각은 FK의 ON DELETE CASCADE로 함께 지워진다.
        tx.executeWithoutResult(status -> notes.deleteById(id));
    }

    public void index(Long noteId) {
        Snapshot note = tx.execute(status -> {
            KnowledgeNote n = get(noteId);
            Topic t = n.getTopic();
            return new Snapshot(n.getId(), n.getRevision(), t.getId(), t.getExam(), t.getName(),
                    n.getTitle(), n.getContent());
        });
        List<String> parts = Chunker.split(note.content());

        // 임베딩 호출은 트랜잭션 밖. 실패하면 벡터 없이 저장해서 키워드 검색은 계속 되게 한다.
        List<float[]> vectors = null;
        if (embeddings.available()) {
            try {
                vectors = embeddings.embed(parts.stream()
                        .map(part -> ChunkStore.searchText(note.topicName(), note.title(), part)).toList());
            } catch (Exception e) {
                log.warn("노트 {} 임베딩 실패, 키워드 검색용으로만 색인합니다: {}", noteId, e.getMessage());
            }
        }

        List<float[]> finalVectors = vectors;
        tx.executeWithoutResult(status -> {
            KnowledgeNote current = notes.findById(noteId).orElse(null);
            if (current == null || current.getRevision() != note.revision()) {
                return; // 그사이 지워졌거나 다시 수정됨. 새 내용의 색인이 따로 돈다.
            }
            chunks.replace(note.noteId(), note.topicId(), note.exam(), note.topicName(), note.title(),
                    parts, finalVectors);
            current.markIndexed(parts.size(), finalVectors != null, clock.instant());
        });
    }

    /** 전체 다시 색인의 결과 */
    public record ReindexResult(int notes, int chunks, boolean embedded, String failure) {
    }

    /**
     * 모든 노트를 다시 색인한다. 임베딩 사용 가능 여부도 다시 확인한다.
     *
     * 노트마다 따로 임베딩을 부르지 않고, 모든 노트의 조각을 모아 묶음으로 호출한다(호출 수를 줄여 무료 한도를 지킨다).
     * 순서는 노트 하나를 색인할 때와 같다: 읽기(짧은 트랜잭션) → 임베딩(트랜잭션 없음) → 노트별 저장(짧은 트랜잭션).
     * 임베딩이 끝내 실패하면 벡터 없이 저장해서 키워드 검색은 계속 되게 하고, 실패 사유를 돌려준다.
     */
    public synchronized ReindexResult reindexAll() {
        embeddings.refresh();
        List<Snapshot> snapshots = tx.execute(status -> notes.findAll().stream().map(n -> {
            Topic t = n.getTopic();
            return new Snapshot(n.getId(), n.getRevision(), t.getId(), t.getExam(), t.getName(),
                    n.getTitle(), n.getContent());
        }).toList());

        List<List<String>> partsByNote = snapshots.stream().map(s -> Chunker.split(s.content())).toList();
        List<String> texts = new java.util.ArrayList<>();
        for (int i = 0; i < snapshots.size(); i++) {
            Snapshot s = snapshots.get(i);
            partsByNote.get(i).forEach(part -> texts.add(ChunkStore.searchText(s.topicName(), s.title(), part)));
        }

        List<float[]> vectors = null;
        String failure = embeddings.available() ? null : embeddings.getUnavailableReason();
        if (embeddings.available()) {
            try {
                vectors = embeddings.embed(texts);
            } catch (Exception e) {
                failure = e.getMessage();
                log.warn("전체 색인의 임베딩 실패, 키워드 검색용으로만 색인합니다: {}", failure);
            }
        }

        int offset = 0;
        for (int i = 0; i < snapshots.size(); i++) {
            Snapshot note = snapshots.get(i);
            List<String> parts = partsByNote.get(i);
            List<float[]> noteVectors = vectors == null ? null : vectors.subList(offset, offset + parts.size());
            offset += parts.size();
            tx.executeWithoutResult(status -> {
                KnowledgeNote current = notes.findById(note.noteId()).orElse(null);
                if (current == null || current.getRevision() != note.revision()) {
                    return;
                }
                chunks.replace(note.noteId(), note.topicId(), note.exam(), note.topicName(), note.title(),
                        parts, noteVectors);
                current.markIndexed(parts.size(), noteVectors != null, clock.instant());
            });
        }
        return new ReindexResult(snapshots.size(), texts.size(), vectors != null, failure);
    }
}
