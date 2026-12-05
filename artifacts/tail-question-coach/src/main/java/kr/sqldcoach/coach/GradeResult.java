package kr.sqldcoach.coach;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/** 채점 요청에 대한 Claude의 JSON 응답 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GradeResult(
        Boolean correct,
        String feedback,
        List<String> flaws,
        String followUpQuestion,
        List<String> summary,
        List<String> weakPoints,
        List<Integer> usedNotes) {

    public boolean hasFollowUp() {
        return followUpQuestion != null && !followUpQuestion.isBlank();
    }
}
