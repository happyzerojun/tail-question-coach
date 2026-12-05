package kr.sqldcoach.coach;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 제공자와 상관없는 부분: 하루 한도 예약, 재시도, 응답에서 JSON만 꺼내 해석·검증. */
abstract class JsonLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(JsonLlmClient.class);
    private static final int MAX_ATTEMPTS = 2;

    private final ObjectMapper objectMapper;
    private final DailyLlmQuota quota;

    JsonLlmClient(ObjectMapper objectMapper, DailyLlmQuota quota) {
        this.objectMapper = objectMapper;
        this.quota = quota;
    }

    /** 시스템 프롬프트와 사용자 메시지를 보내고 응답 본문 텍스트를 돌려준다. */
    protected abstract String call(String system, String user);

    /** 키가 없을 때 화면에 보여 줄 안내. */
    protected abstract String notConfiguredMessage();

    @Override
    public <T, R> R askJson(String system, String user, Class<T> type, Function<T, R> validate) {
        if (!isConfigured()) {
            throw new LlmUnavailableException(notConfiguredMessage());
        }
        CoachException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            // 시도마다 한 건씩 예약한다. 제공자 무료 한도도 요청 단위로 세기 때문이다.
            quota.reserve();
            try {
                String text = call(system, user);
                T parsed = objectMapper.readValue(extractJson(text), type);
                return validate.apply(parsed);
            } catch (LlmUnavailableException e) {
                throw e;
            } catch (CoachException e) {
                last = e;
            } catch (Exception e) {
                last = new CoachException("AI 응답을 처리하지 못했습니다.", e);
            }
            log.warn("AI 호출 실패 ({}번째 시도): {}", attempt, last.getMessage(), last.getCause());
        }
        throw last;
    }

    /** 코드펜스나 앞뒤 설명이 붙어 와도 JSON 객체 부분만 꺼낸다. */
    static String extractJson(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new CoachException("AI 응답에서 JSON을 찾지 못했습니다.");
        }
        return text.substring(start, end + 1);
    }
}
