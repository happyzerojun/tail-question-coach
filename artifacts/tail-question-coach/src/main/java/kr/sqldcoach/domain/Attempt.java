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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.List;

/**
 * 한 번의 답변과 그 채점 결과.
 * step 0은 문제 자체에 대한 답과 이유, step 1~3은 꼬리질문에 대한 답이다.
 * roundNo는 같은 문제를 몇 번째로 푸는지(1 = 처음, 2 이상 = 복습)를 뜻한다.
 */
@Entity
@Table(
        name = "attempt",
        indexes = @Index(name = "idx_attempt_question", columnList = "question_id"),
        uniqueConstraints = @UniqueConstraint(
                name = "uq_attempt_question_round_step",
                columnNames = {"question_id", "round_no", "step"}))
public class Attempt {

    public static final int MAX_FOLLOW_UPS = 3;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Column(name = "round_no", nullable = false)
    private int roundNo;

    @Column(nullable = false)
    private int step;

    /** 꼬리질문 내용. step 0에서는 비어 있다. */
    @Column(columnDefinition = "text")
    private String prompt;

    @Column(columnDefinition = "text")
    private String answer;

    /** step 0에서 답을 고른 이유 */
    @Column(columnDefinition = "text")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttemptStatus status;

    private Boolean correct;

    @Column(columnDefinition = "text")
    private String feedback;

    /** 이유(설명)에서 발견된 허점 */
    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "text")
    private List<String> flaws;

    /** 이 답변으로 문제 풀이가 끝났는지 */
    @Column(nullable = false)
    private boolean finalStep;

    /** 풀이가 끝났을 때의 핵심 개념 요약 3줄 */
    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "text")
    private List<String> summary;

    /** 풀이 전체에서 틀린 지점 */
    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "text")
    private List<String> weakPoints;

    /** 채점할 때 근거로 쓴 개념 노트 조각 */
    @Convert(converter = EvidenceListConverter.class)
    @Column(columnDefinition = "text")
    private List<Evidence> evidence;

    @Column(length = 500)
    private String errorMessage;

    private Instant gradingStartedAt;

    private Instant gradedAt;

    @Column(nullable = false)
    private Instant createdAt;

    protected Attempt() {
    }

    public Attempt(Question question, int roundNo, int step, String prompt, Instant now) {
        this.question = question;
        this.roundNo = roundNo;
        this.step = step;
        this.prompt = prompt;
        this.status = AttemptStatus.AWAITING;
        this.createdAt = now;
    }

    public void grade(boolean correct, String feedback, List<String> flaws, List<Evidence> evidence, Instant now) {
        this.evidence = evidence;
        this.correct = correct;
        this.feedback = feedback;
        this.flaws = flaws;
        this.status = AttemptStatus.GRADED;
        this.errorMessage = null;
        this.gradedAt = now;
    }

    public void finish(List<String> summary, List<String> weakPoints) {
        this.finalStep = true;
        this.summary = summary;
        this.weakPoints = weakPoints;
    }

    public boolean isGraded() {
        return status == AttemptStatus.GRADED;
    }

    public boolean isWrong() {
        return isGraded() && Boolean.FALSE.equals(correct);
    }

    /** 화면에 보여 줄 답. 4지선다는 번호와 보기 내용을 함께 보여 준다. */
    public String getAnswerText() {
        if (step == 0 && question.isMultipleChoice() && answer != null && answer.matches("[1-4]")) {
            return answer + "번. " + question.getChoices().get(Integer.parseInt(answer) - 1);
        }
        return answer;
    }

    public String getStepLabel() {
        return step == 0 ? "문제 답변" : "꼬리질문 " + step + "단계";
    }

    public Long getId() {
        return id;
    }

    public Question getQuestion() {
        return question;
    }

    public int getRoundNo() {
        return roundNo;
    }

    public int getStep() {
        return step;
    }

    public String getPrompt() {
        return prompt;
    }

    public String getAnswer() {
        return answer;
    }

    public String getReason() {
        return reason;
    }

    public AttemptStatus getStatus() {
        return status;
    }

    public Boolean getCorrect() {
        return correct;
    }

    public String getFeedback() {
        return feedback;
    }

    public List<String> getFlaws() {
        return flaws;
    }

    public boolean isFinalStep() {
        return finalStep;
    }

    public List<String> getSummary() {
        return summary;
    }

    public List<String> getWeakPoints() {
        return weakPoints;
    }

    public List<Evidence> getEvidence() {
        return evidence == null ? List.of() : evidence;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getGradingStartedAt() {
        return gradingStartedAt;
    }

    public Instant getGradedAt() {
        return gradedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
