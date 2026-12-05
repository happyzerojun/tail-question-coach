package kr.sqldcoach.domain;

public enum QuestionType {
    MULTIPLE_CHOICE("4지선다"),
    SQL_RESULT("SQL 결과 예측"),
    SHORT_ANSWER("주관식");

    private final String label;

    QuestionType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
