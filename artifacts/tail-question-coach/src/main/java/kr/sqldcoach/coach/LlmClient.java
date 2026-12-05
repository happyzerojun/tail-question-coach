package kr.sqldcoach.coach;

import java.util.function.Function;

/** 출제·채점에 쓰는 LLM. 구현은 LLM_PROVIDER로 고른다(anthropic 기본, gemini). DB를 모르고 트랜잭션 밖에서만 호출된다. */
public interface LlmClient {

    /**
     * JSON 객체 하나를 돌려 달라고 요청하고 해석한다.
     *
     * @param validate 해석한 값을 검증·정리한다. 형식이 맞지 않으면 CoachException을 던진다.
     * @throws LlmUnavailableException 키가 없거나 사용 한도를 넘어 지금은 호출할 수 없을 때
     */
    <T, R> R askJson(String system, String user, Class<T> type, Function<T, R> validate);

    /** 출제·채점을 할 수 있는 상태인지(키가 있는지). */
    boolean isConfigured();
}
