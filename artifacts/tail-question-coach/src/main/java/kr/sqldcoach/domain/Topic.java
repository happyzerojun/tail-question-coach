package kr.sqldcoach.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** SQLD 과목의 세부 주제. */
@Entity
@Table(name = "topic")
public class Topic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 1 = 데이터 모델링의 이해, 2 = SQL 기본 및 활용 */
    @Column(nullable = false)
    private int subject;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(nullable = false)
    private int sortOrder;

    protected Topic() {
    }

    public Topic(int subject, String name, String description, int sortOrder) {
        this.subject = subject;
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

    public String getSubjectName() {
        return subject == 1 ? "1과목 데이터 모델링의 이해" : "2과목 SQL 기본 및 활용";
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
