package kr.sqldcoach.coach;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Replit AI Integrations를 통해 Claude를 호출하고, 응답을 JSON으로 해석한다.
 * 이 클래스는 DB를 전혀 모른다. 트랜잭션 밖에서만 호출된다.
 */
@Component
public class ClaudeClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);
    private static final int MAX_ATTEMPTS = 2;

    private final AnthropicClient client;
    private final ObjectMapper objectMapper;
    private final String model;
    private final long maxTokens;

    public ClaudeClient(
            ObjectMapper objectMapper,
            @Value("${AI_INTEGRATIONS_ANTHROPIC_BASE_URL:}") String baseUrl,
            @Value("${AI_INTEGRATIONS_ANTHROPIC_API_KEY:}") String apiKey,
            @Value("${coach.model}") String model,
            @Value("${coach.max-tokens}") long maxTokens) {
        if (baseUrl.isBlank() || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "AI_INTEGRATIONS_ANTHROPIC_BASE_URL, AI_INTEGRATIONS_ANTHROPIC_API_KEY 환경 변수가 필요합니다.");
        }
        this.client = AnthropicOkHttpClient.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .timeout(Duration.ofSeconds(120))
                .maxRetries(1)
                .build();
        this.objectMapper = objectMapper;
        this.model = model;
        this.maxTokens = maxTokens;
    }

    /**
     * JSON 객체 하나를 돌려 달라고 요청하고 해석한다.
     *
     * @param validate 해석한 값을 검증·정리한다. 형식이 맞지 않으면 CoachException을 던진다.
     */
    public <T, R> R askJson(String system, String user, Class<T> type, Function<T, R> validate) {
        CoachException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                String text = call(system, user);
                T parsed = objectMapper.readValue(extractJson(text), type);
                return validate.apply(parsed);
            } catch (CoachException e) {
                last = e;
            } catch (Exception e) {
                last = new CoachException("Claude 응답을 처리하지 못했습니다.", e);
            }
            log.warn("Claude 호출 실패 ({}번째 시도): {}", attempt, last.getMessage(), last.getCause());
        }
        throw last;
    }

    private String call(String system, String user) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens)
                .system(system)
                .addUserMessage(user)
                .build();
        Message message = client.messages().create(params);
        String text = message.content().stream()
                .flatMap(block -> block.text().stream())
                .map(block -> block.text())
                .collect(Collectors.joining());
        if (text.isBlank()) {
            throw new CoachException("Claude 응답이 비어 있습니다.");
        }
        return text;
    }

    /** 코드펜스나 앞뒤 설명이 붙어 와도 JSON 객체 부분만 꺼낸다. */
    private static String extractJson(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new CoachException("Claude 응답에서 JSON을 찾지 못했습니다.");
        }
        return text.substring(start, end + 1);
    }
}
