package kr.sqldcoach.coach;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Gemini로 출제·채점한다 (LLM_PROVIDER=gemini). 공개 데모용: 결제 계정을 연결하지 않은 프로젝트의 키를 쓰면
 * 무료 한도를 넘어도 과금되지 않고 429로 거절된다.
 *
 * <p>Gemini API의 OpenAI 호환 엔드포인트(chat/completions)를 쓴다. 임베딩과 같은 방식이고 SDK가 필요 없다.
 * 키는 GEMINI_API_KEY로만 받고 Authorization 헤더로만 보낸다. 로그와 오류 문구에는 남기지 않는다.
 */
@Component
@ConditionalOnProperty(name = "coach.llm.provider", havingValue = "gemini")
public class GeminiClient extends JsonLlmClient {

    static final String RATE_LIMITED_MESSAGE =
            "AI 무료 사용량이 지금 가득 찼습니다. 1분쯤 뒤에, 그래도 안 되면 내일 다시 시도해 주세요.";
    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    private final ObjectMapper objectMapper;
    // HTTP/1.1 고정: 임베딩 클라이언트와 같은 이유(일부 프록시가 HTTP/2 업그레이드를 거부해 원인 없는 502가 남).
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10)).build();
    private final String endpoint;
    private final String apiKey;
    private final String model;
    private final String reasoningEffort;
    private final Duration timeout;

    public GeminiClient(ObjectMapper objectMapper,
                        DailyLlmQuota quota,
                        @Value("${coach.llm.gemini.base-url}") String baseUrl,
                        @Value("${GEMINI_API_KEY:}") String apiKey,
                        @Value("${coach.llm.gemini.model}") String model,
                        @Value("${coach.llm.gemini.reasoning-effort:}") String reasoningEffort,
                        @Value("${coach.llm.gemini.timeout-seconds:120}") long timeoutSeconds) {
        super(objectMapper, quota);
        this.objectMapper = objectMapper;
        this.endpoint = baseUrl.strip().replaceAll("/+$", "") + "/chat/completions";
        this.apiKey = apiKey.strip();
        this.model = model;
        this.reasoningEffort = reasoningEffort.strip();
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        if (this.apiKey.isEmpty()) {
            log.warn("GEMINI_API_KEY가 없습니다. 출제·채점은 꺼지고 노트 보기와 검색만 동작합니다.");
        } else {
            log.info("출제·채점에 Gemini 사용: model={}", model);
        }
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Override
    protected String notConfiguredMessage() {
        return "Gemini API 키가 설정되지 않아 출제·채점을 할 수 없습니다. GEMINI_API_KEY 환경 변수를 넣고 다시 시작해 주세요.";
    }

    @Override
    protected String call(String system, String user) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", model);
        var messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", system);
        messages.addObject().put("role", "user").put("content", user);
        if (!reasoningEffort.isEmpty()) {
            body.put("reasoning_effort", reasoningEffort);
        }

        HttpResponse<String> response;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(timeout)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CoachException("Gemini 호출이 중단되었습니다.", e);
        } catch (IOException e) {
            throw new CoachException("Gemini에 연결하지 못했습니다.", e);
        }

        int status = response.statusCode();
        if (status == 429) {
            // 무료 한도(분당·일일) 초과. 바로 다시 보내도 같으므로 재시도하지 않고 원인을 보여 준다.
            log.warn("Gemini 한도 초과(429): {}", abbreviate(response.body()));
            throw new LlmUnavailableException(RATE_LIMITED_MESSAGE);
        }
        if (status == 401 || status == 403) {
            log.error("Gemini 인증 실패({}): {}", status, abbreviate(response.body()));
            throw new LlmUnavailableException("Gemini API 키가 올바르지 않아 출제·채점을 할 수 없습니다.");
        }
        if (status / 100 != 2) {
            throw new CoachException("Gemini 응답 오류 " + status + ": " + abbreviate(response.body()));
        }
        try {
            JsonNode content = objectMapper.readTree(response.body())
                    .path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new CoachException("Gemini 응답이 비어 있습니다.");
            }
            return content.asText();
        } catch (IOException e) {
            throw new CoachException("Gemini 응답을 해석하지 못했습니다.", e);
        }
    }

    private static String abbreviate(String body) {
        if (body == null) {
            return "";
        }
        String oneLine = body.replaceAll("\\s+", " ");
        return oneLine.length() <= 300 ? oneLine : oneLine.substring(0, 300) + "…";
    }
}
