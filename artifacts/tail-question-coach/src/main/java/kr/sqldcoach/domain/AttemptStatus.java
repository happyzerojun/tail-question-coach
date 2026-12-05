package kr.sqldcoach.domain;

public enum AttemptStatus {
    /** 질문이 주어졌고 답을 기다리는 상태 */
    AWAITING,
    /** 답이 저장됐고 Claude가 채점 중인 상태 */
    GRADING,
    GRADED,
    /** 채점 호출이 실패한 상태. 답은 남아 있어 다시 시도할 수 있다. */
    FAILED
}
