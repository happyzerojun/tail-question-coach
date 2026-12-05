package kr.sqldcoach.coach;

/**
 * 지금은 AI를 부를 수 없는 경우(키 없음, 하루 한도 소진, 제공자 쪽 한도 초과).
 * 곧바로 다시 시도해도 결과가 같으므로 일반 오류와 구분하고, 원인 문구를 그대로 화면에 보여 준다.
 */
public class LlmUnavailableException extends CoachException {

    public LlmUnavailableException(String message) {
        super(message);
    }
}
