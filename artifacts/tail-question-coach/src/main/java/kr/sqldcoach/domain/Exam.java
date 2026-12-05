package kr.sqldcoach.domain;

/** 준비하는 시험. 주제, 오답노트, 복습, 개념 노트가 모두 시험별로 나뉜다. */
public enum Exam {
    SQLD("SQLD", "SQLD", "SQL 개발자 자격시험"),
    ENGINEER_WRITTEN("정보처리기사 필기", "정처기 필기", "정보처리기사 필기시험"),
    ENGINEER_PRACTICAL("정보처리기사 실기", "정처기 실기", "정보처리기사 실기시험");

    private final String label;
    private final String shortLabel;
    private final String fullName;

    Exam(String label, String shortLabel, String fullName) {
        this.label = label;
        this.shortLabel = shortLabel;
        this.fullName = fullName;
    }

    /** 쿠키나 주소에서 받은 값을 해석한다. 알 수 없는 값이면 SQLD로 본다. */
    public static Exam parse(String value) {
        if (value != null) {
            for (Exam exam : values()) {
                if (exam.name().equals(value)) {
                    return exam;
                }
            }
        }
        return SQLD;
    }

    public String getLabel() {
        return label;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public String getFullName() {
        return fullName;
    }
}
