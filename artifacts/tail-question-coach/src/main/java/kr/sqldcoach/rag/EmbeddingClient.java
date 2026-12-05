package kr.sqldcoach.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * OpenAI 호환 임베딩 API 호출. DB를 모르며 트랜잭션 밖에서만 호출된다.
 *
 * 기본 주소는 Replit AI Integrations(OpenAI)이다. 이 프록시가 임베딩을 지원하지 않으면
 * available()이 false가 되고, 앱은 키워드 검색만으로 동작한다.
 * EMBEDDING_BASE_URL, EMBEDDING_API_KEY 환경 변수로 다른 임베딩 서비스를 지정할 수 있다.
 */
@Component
public class EmbeddingClient {

    public static final int DIMENSIONS = 1536;

    private static final Logger log = LoggerFactory.getLogger(EmbeddingClient.class);

    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String baseUrl;
    private final String apiKey;
    private final String model;

    private volatile Boolean available;
    private volatile String unavailableReason;

    public EmbeddingClient(ObjectMapper objectMapper,
                           @Value("${rag.embedding.base-url:}") String baseUrl,
                           @Value("${rag.embedding.api-key:}") String apiKey,
                           @Value("${rag.embedding.model}") String model) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.apiKey = apiKey;
        this.model = model;
    }

    /** 임베딩을 쓸 수 있는지. 처음 물을 때 한 번 호출해 보고 결과를 기억한다. */
    public boolean available() {
        if (available == null) {
            refresh();
        }
        return available;
    }

    /** 임베딩 사용 가능 여부를 다시 확인한다. */
    public synchronized void refresh() {
        if (baseUrl.isBlank() || apiKey.isBlank()) {
            available = false;
            unavailableReason = "임베딩 서비스 주소와 키가 설정되어 있지 않습니다.";
            return;
        }
        try {
            float[] vector = request(List.of("확인")).get(0);
            if (vector.length != DIMENSIONS) {
                throw new IllegalStateException("벡터 차원이 " + vector.length + "입니다. " + DIMENSIONS + "차원이어야 합니다.");
            }
            available = true;
            unavailableReason = null;
            log.info("임베딩 사용 가능: {}", model);
        } catch (Exception e) {
            available = false;
            unavailableReason = e.getMessage();
            log.warn("임베딩을 쓸 수 없어 키워드 검색만 사용합니다: {}", e.getMessage());
        }
    }

    public String getModel() {
        return model;
    }

    public String getUnavailableReason() {
        return unavailableReason;
    }

    public List<float[]> embed(List<String> texts) {
        if (!available()) {
            throw new IllegalStateException("임베딩을 쓸 수 없습니다.");
        }
        try {
            return request(texts);
        } catch (Exception e) {
            throw new IllegalStateException("임베딩 호출에 실패했습니다: " + e.getMessage(), e);
        }
    }

    private List<float[]> request(List<String> texts) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("model", model, "input", texts));
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/embeddings"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            JsonNode error = objectMapper.readTree(response.body()).path("error").path("message");
            throw new IllegalStateException("HTTP " + response.statusCode()
                    + (error.isTextual() ? " " + error.asText() : ""));
        }
        List<float[]> vectors = new ArrayList<>();
        for (JsonNode item : objectMapper.readTree(response.body()).path("data")) {
            JsonNode values = item.path("embedding");
            float[] vector = new float[values.size()];
            for (int i = 0; i < vector.length; i++) {
                vector[i] = (float) values.get(i).asDouble();
            }
            vectors.add(vector);
        }
        if (vectors.size() != texts.size()) {
            throw new IllegalStateException("임베딩 개수가 요청과 다릅니다.");
        }
        return vectors;
    }
}
