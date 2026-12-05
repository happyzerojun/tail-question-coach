package kr.sqldcoach.domain;

import jakarta.persistence.Column;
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
import java.time.LocalDate;

/** 간격 반복 복습 일정. stage 1, 2, 3이 각각 1일, 3일, 7일 뒤 복습이다. */
@Entity
@Table(name = "review_schedule", indexes = {
        @Index(name = "idx_review_schedule_question", columnList = "question_id"),
        @Index(name = "idx_review_schedule_status_due", columnList = "status, due_date")
})
public class ReviewSchedule {

    private static final int[] INTERVAL_DAYS = {1, 3, 7};
    public static final int LAST_STAGE = INTERVAL_DAYS.length;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Column(nullable = false)
    private int stage;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReviewStatus status;

    /** 복습 풀이에서 문제와 꼬리질문을 모두 맞혔는지 */
    private Boolean passed;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant completedAt;

    protected ReviewSchedule() {
    }

    public ReviewSchedule(Question question, int stage, LocalDate today, Instant now) {
        this.question = question;
        this.stage = stage;
        this.dueDate = today.plusDays(INTERVAL_DAYS[stage - 1]);
        this.status = ReviewStatus.PENDING;
        this.createdAt = now;
    }

    public void complete(boolean passed, Instant now) {
        this.status = ReviewStatus.DONE;
        this.passed = passed;
        this.completedAt = now;
    }

    public int getIntervalDays() {
        return INTERVAL_DAYS[stage - 1];
    }

    public Long getId() {
        return id;
    }

    public Question getQuestion() {
        return question;
    }

    public int getStage() {
        return stage;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public ReviewStatus getStatus() {
        return status;
    }

    public Boolean getPassed() {
        return passed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
