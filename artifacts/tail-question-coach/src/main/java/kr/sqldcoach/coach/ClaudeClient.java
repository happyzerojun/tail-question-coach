package kr.sqldcoach.coach;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Claude로 출제·채점한다 (LLM_PROVIDER=anthropic, 기본값).
 *
 * <p>연결 정보는 두 가지 중 하나로 받는다. 주소와 키는 반드시 같은 쌍에서 가져온다(키가 엉뚱한 곳으로 나가지 않게).
 * <ol>
 *   <li>Replit AI Integrations: AI_INTEGRATIONS_ANTHROPIC_BASE_URL + AI_INTEGRATIONS_ANTHROPIC_API_KEY</li>
 *   <li>Anthropic API 직접 호출: ANTHROPIC_API_KEY (+ 선택 ANTHROPIC_BASE_URL, 기본 https://api.anthropic.com)</li>
 * </ol>
 * 둘 다 없으면 서버는 그대로 뜨고, 출제·채점을 요청할 때만 키가 없다는 안내를 남긴다.
 */
@Component
@ConditionalOnProperty(name = "coach.llm.provider", havingValue = "anthropic", matchIfMissing = true)
public class ClaudeClient extends JsonLlmClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);
    private static final String DEFAULT_BASE_URL = "https://api.anthropic.com";

    /** 키가 없으면 null. */
    private final AnthropicClient client;
    private final String model;
    private final long maxTokens;

    public ClaudeClient(
            ObjectMapper objectMapper,
            DailyLlmQuota quota,
            @Value("${AI_INTEGRATIONS_ANTHROPIC_BASE_URL:}") String integrationBaseUrl,
            @Value("${AI_INTEGRATIONS_ANTHROPIC_API_KEY:}") String integrationApiKey,
            @Value("${ANTHROPIC_BASE_URL:}") String directBaseUrl,
            @Value("${ANTHROPIC_API_KEY:}") String directApiKey,
            @Value("${coach.model}") String model,
            @Value("${coach.max-tokens}") long maxTokens) {
        super(objectMapper, quota);
        String baseUrl = null;
        String apiKey = null;
        if (!integrationBaseUrl.isBlank() && !integrationApiKey.isBlank()) {
            baseUrl = integrationBaseUrl;
            apiKey = integrationApiKey;
        } else if (!directApiKey.isBlank()) {
            baseUrl = directBaseUrl.isBlank() ? DEFAULT_BASE_URL : directBaseUrl;
            apiKey = directApiKey;
        }
        if (apiKey == null) {
            log.warn("Claude API 키가 없습니다. 출제·채점은 꺼지고 노트 보기와 검색만 동작합니다. "
                    + "ANTHROPIC_API_KEY를 설정하면 켜집니다.");
            this.client = null;
        } else {
            this.client = AnthropicOkHttpClient.builder()
                    .baseUrl(baseUrl)
                    .apiKey(apiKey)
                    .timeout(Duration.ofSeconds(120))
                    .maxRetries(1)
                    .build();
        }
        this.model = model;
        this.maxTokens = maxTokens;
    }

    @Override
    public boolean isConfigured() {
        return client != null;
    }

    @Override
    protected String notConfiguredMessage() {
        return "Claude API 키가 설정되지 않아 출제·채점을 할 수 없습니다. ANTHROPIC_API_KEY 환경 변수를 넣고 다시 시작해 주세요.";
    }

    @Override
    protected String call(String system, String user) {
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
}
