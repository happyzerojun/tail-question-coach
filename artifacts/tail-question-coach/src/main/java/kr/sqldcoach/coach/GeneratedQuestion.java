package kr.sqldcoach.coach;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/** 출제 요청에 대한 Claude의 JSON 응답 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GeneratedQuestion(
        String stem,
        String code,
        List<String> choices,
        String answer,
        String explanation,
        String keyConcept,
        List<Integer> usedNotes) {
}
