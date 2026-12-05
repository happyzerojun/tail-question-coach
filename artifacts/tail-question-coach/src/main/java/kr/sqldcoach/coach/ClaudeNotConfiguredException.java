package kr.sqldcoach.coach;

/** Claude API 키가 없어 출제·채점을 할 수 없을 때. 재시도해도 결과가 같으므로 따로 구분한다. */
public class ClaudeNotConfiguredException extends CoachException {

    public static final String MESSAGE =
            "Claude API 키가 설정되지 않아 출제·채점을 할 수 없습니다. ANTHROPIC_API_KEY 환경 변수를 넣고 다시 시작해 주세요.";

    public ClaudeNotConfiguredException() {
        super(MESSAGE);
    }
}
