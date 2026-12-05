package kr.sqldcoach.coach;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 가짜 OpenAI 호환 서버로 요청 모양, 응답 해석, 오류 처리(429는 재시도하지 않음)를 확인한다. */
class GeminiClientTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final DailyLlmQuota noLimit = new DailyLlmQuota(null, 0, Clock.systemUTC());
    private final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private final List<String> authHeaders = new CopyOnWriteArrayList<>();
    private final AtomicInteger status = new AtomicInteger(200);
    private volatile String responseBody;
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/openai/chat/completions", exchange -> {
            requests.add(mapper.readTree(exchange.getRequestBody()));
            authHeaders.add(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private GeminiClient client(String apiKey) {
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta/openai/";
        return new GeminiClient(mapper, noLimit, base, apiKey, "gemini-test-model", "low", 5);
    }

    private static String completion(String content) {
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":"
                + new ObjectMapper().valueToTree(content) + "}}]}";
    }

    @Test
    void 요청을_OpenAI_호환_형식으로_보내고_코드펜스_안의_JSON을_해석한다() {
        responseBody = completion("설명입니다\n```json\n{\"answer\": 3}\n```");

        Integer answer = client("test-key").askJson("시스템 지시", "사용자 질문", Map.class,
                parsed -> (Integer) parsed.get("answer"));

        assertThat(answer).isEqualTo(3);
        assertThat(authHeaders).containsExactly("Bearer test-key");
        JsonNode sent = requests.get(0);
        assertThat(sent.path("model").asText()).isEqualTo("gemini-test-model");
        assertThat(sent.path("reasoning_effort").asText()).isEqualTo("low");
        assertThat(sent.path("messages").get(0).path("role").asText()).isEqualTo("system");
        assertThat(sent.path("messages").get(0).path("content").asText()).isEqualTo("시스템 지시");
        assertThat(sent.path("messages").get(1).path("content").asText()).isEqualTo("사용자 질문");
    }

    @Test
    void 한도_초과_429는_다시_보내지_않고_원인_안내를_던진다() {
        status.set(429);
        responseBody = "{\"error\":{\"code\":429,\"status\":\"RESOURCE_EXHAUSTED\"}}";

        assertThatThrownBy(() -> client("test-key").askJson("s", "u", Map.class, m -> m))
                .isInstanceOf(LlmUnavailableException.class)
                .hasMessage(GeminiClient.RATE_LIMITED_MESSAGE);
        assertThat(requests).hasSize(1);
    }

    @Test
    void 서버_오류는_한_번_더_시도한_뒤_일반_오류로_끝난다() {
        status.set(500);
        responseBody = "{\"error\":\"internal\"}";

        assertThatThrownBy(() -> client("test-key").askJson("s", "u", Map.class, m -> m))
                .isInstanceOf(CoachException.class)
                .isNotInstanceOf(LlmUnavailableException.class);
        assertThat(requests).hasSize(2);
    }

    @Test
    void 키가_없으면_호출하지_않고_안내를_던진다() {
        responseBody = completion("{}");

        GeminiClient client = client("");

        assertThat(client.isConfigured()).isFalse();
        assertThatThrownBy(() -> client.askJson("s", "u", Map.class, m -> m))
                .isInstanceOf(LlmUnavailableException.class)
                .hasMessageContaining("GEMINI_API_KEY");
        assertThat(requests).isEmpty();
    }
}
