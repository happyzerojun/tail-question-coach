package kr.sqldcoach.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** 주제별 핵심 개념 노트. 문단 단위 조각(note_chunk)으로 나뉘어 검색에 쓰인다. */
@Entity
@Table(name = "knowledge_note", indexes = @Index(name = "idx_knowledge_note_topic", columnList = "topic_id"))
public class KnowledgeNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "topic_id", nullable = false)
    private Topic topic;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    /** 내용이 바뀔 때마다 1씩 오른다. 색인이 끝났을 때 그사이 노트가 또 바뀌었는지 확인하는 데 쓴다. */
    @Column(nullable = false)
    private int revision;

    @Column(nullable = false)
    private int chunkCount;

    /** 조각에 임베딩 벡터가 들어 있는지 */
    @Column(nullable = false)
    private boolean embedded;

    private Instant indexedAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected KnowledgeNote() {
    }

    public KnowledgeNote(Topic topic, String title, String content, Instant now) {
        this.topic = topic;
        this.title = title;
        this.content = content;
        this.revision = 1;
        this.updatedAt = now;
    }

    public void edit(Topic topic, String title, String content, Instant now) {
        this.topic = topic;
        this.title = title;
        this.content = content;
        this.revision++;
        this.updatedAt = now;
    }

    public void markIndexed(int chunkCount, boolean embedded, Instant now) {
        this.chunkCount = chunkCount;
        this.embedded = embedded;
        this.indexedAt = now;
    }

    public Long getId() {
        return id;
    }

    public Topic getTopic() {
        return topic;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public int getRevision() {
        return revision;
    }

    public int getChunkCount() {
        return chunkCount;
    }

    public boolean isEmbedded() {
        return embedded;
    }

    public Instant getIndexedAt() {
        return indexedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
