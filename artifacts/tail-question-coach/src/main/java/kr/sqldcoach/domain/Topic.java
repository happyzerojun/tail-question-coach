package kr.sqldcoach.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** 시험 과목(실기는 문제 유형)의 세부 주제. */
@Entity
@Table(
        name = "topic",
        indexes = @Index(name = "idx_topic_exam", columnList = "exam"),
        uniqueConstraints = @UniqueConstraint(name = "uq_topic_exam_name", columnNames = {"exam", "name"}))
public class Topic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 기존에 SQLD만 있던 행은 기본값 SQLD가 된다. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(30) not null default 'SQLD'")
    private Exam exam;

    /** 과목 번호. 실기는 문제 유형 번호 */
    @Column(nullable = false)
    private int subject;

    @Column(length = 100)
    private String subjectName;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(nullable = false)
    private int sortOrder;

    protected Topic() {
    }

    public Topic(Exam exam, int subject, String subjectName, String name, String description, int sortOrder) {
        this.exam = exam;
        this.subject = subject;
        this.subjectName = subjectName;
        this.name = name;
        this.description = description;
        this.sortOrder = sortOrder;
    }

    public Long getId() {
        return id;
    }

    public int getSubject() {
        return subject;
    }

    public void describe(int subject, String subjectName, String description, int sortOrder) {
        this.subject = subject;
        this.subjectName = subjectName;
        this.description = description;
        this.sortOrder = sortOrder;
    }

    public Exam getExam() {
        return exam;
    }

    public String getSubjectName() {
        return subjectName;
    }

    /** 문제 유형을 고를 수 있는 주제인지. SQLD 2과목만 4지선다와 SQL 결과 예측 중에 고른다. */
    public boolean isTypeChoice() {
        return exam == Exam.SQLD && subject == 2;
    }

    /** 유형을 고르지 않는 주제의 문제 유형 */
    public QuestionType getFixedType() {
        return exam == Exam.ENGINEER_PRACTICAL ? QuestionType.SHORT_ANSWER : QuestionType.MULTIPLE_CHOICE;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
