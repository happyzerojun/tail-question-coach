package kr.sqldcoach.domain;

public enum QuestionStatus {
    /** Claude에게 출제를 요청한 상태 */
    GENERATING,
    READY,
    FAILED
}
