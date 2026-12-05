package kr.sqldcoach.coach;

import java.util.List;
import kr.sqldcoach.domain.Exam;

/** 채점 요청에 필요한 문제와 지금까지의 문답. DB 엔티티 대신 값만 담아 트랜잭션 밖으로 넘긴다. */
public record Transcript(
        Exam exam,
        String typeLabel,
        String topicName,
        boolean multipleChoice,
        String stem,
        String code,
        List<String> choices,
        String correctAnswer,
        String explanation,
        List<Turn> previousTurns,
        Turn current) {

    public record Turn(int step, String prompt, String answer, String reason, Boolean correct) {
    }
}
