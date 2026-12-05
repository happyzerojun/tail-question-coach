package kr.sqldcoach.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;

/** Claude가 출제한 문제 1개. 복습 때는 같은 문제를 새 회차로 다시 푼다. */
@Entity
@Table(name = "question", indexes = @Index(name = "idx_question_topic", columnList = "topic_id"))
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "topic_id", nullable = false)
    private Topic topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionStatus status;

    /** 출제 버튼을 연타해도 문제가 하나만 만들어지도록 화면이 함께 보내는 키 */
    @Column(nullable = false, unique = true, length = 64)
    private String requestKey;

    @Column(columnDefinition = "text")
    private String stem;

    /** 테이블 데이터와 SQL처럼 고정폭으로 보여 줄 부분 */
    @Column(columnDefinition = "text")
    private String code;

    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "text")
    private List<String> choices;

    /** 4지선다는 보기 번호(1~4), SQL 결과 예측은 기대 결과 */
    @Column(columnDefinition = "text")
    private String correctAnswer;

    @Column(columnDefinition = "text")
    private String explanation;

    @Column(length = 200)
    private String keyConcept;

    /** 출제할 때 근거로 쓴 개념 노트 조각 */
    @Convert(converter = EvidenceListConverter.class)
    @Column(columnDefinition = "text")
    private List<Evidence> evidence;

    @Column(length = 500)
    private String errorMessage;

    @Column(nullable = false)
    private Instant generationStartedAt;

    @Column(nullable = false)
    private Instant createdAt;

    protected Question() {
    }

    public Question(Topic topic, QuestionType type, String requestKey, Instant now) {
        this.topic = topic;
        this.type = type;
        this.requestKey = requestKey;
        this.status = QuestionStatus.GENERATING;
        this.generationStartedAt = now;
        this.createdAt = now;
    }

    public void fill(String stem, String code, List<String> choices, String correctAnswer,
                     String explanation, String keyConcept, List<Evidence> evidence) {
        this.stem = stem;
        this.code = code;
        this.choices = choices;
        this.correctAnswer = correctAnswer;
        this.explanation = explanation;
        this.keyConcept = keyConcept;
        this.evidence = evidence;
        this.status = QuestionStatus.READY;
        this.errorMessage = null;
    }

    public boolean isMultipleChoice() {
        return type == QuestionType.MULTIPLE_CHOICE;
    }

    /** 화면에 보여 줄 정답 문구 */
    public String getCorrectAnswerText() {
        if (!isMultipleChoice() || correctAnswer == null) {
            return correctAnswer;
        }
        int index = Integer.parseInt(correctAnswer) - 1;
        return correctAnswer + "번. " + choices.get(index);
    }

    public Long getId() {
        return id;
    }

    public Topic getTopic() {
        return topic;
    }

    public QuestionType getType() {
        return type;
    }

    public QuestionStatus getStatus() {
        return status;
    }

    public String getRequestKey() {
        return requestKey;
    }

    public String getStem() {
        return stem;
    }

    public String getCode() {
        return code;
    }

    public List<String> getChoices() {
        return choices;
    }

    public String getCorrectAnswer() {
        return correctAnswer;
    }

    public String getExplanation() {
        return explanation;
    }

    public List<Evidence> getEvidence() {
        return evidence == null ? List.of() : evidence;
    }

    /** 답 입력 칸의 이름 */
    public String getAnswerLabel() {
        return type == QuestionType.SQL_RESULT ? "예상 결과" : "답";
    }

    public String getKeyConcept() {
        return keyConcept;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getGenerationStartedAt() {
        return generationStartedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
