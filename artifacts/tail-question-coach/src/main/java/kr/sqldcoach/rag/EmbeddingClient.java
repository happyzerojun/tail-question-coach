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
 * 기본값은 Gemini API의 OpenAI 호환 엔드포인트와 gemini-embedding-001 모델이다.
 * 키(EMBEDDING_API_KEY)가 없거나 호출이 되지 않으면 available()이 false가 되고 앱은 키워드 검색만 쓴다.
 * 주소가 Gemini API 그대로이고 EMBEDDING_API_KEY가 비어 있으면 출제·채점용 GEMINI_API_KEY를 같이 쓴다.
 * 같은 서비스로만 보내므로 키가 다른 곳으로 나가지 않는다. 주소를 바꿨다면 대신 쓰지 않는다.
 * 키는 Authorization 헤더로만 보내며 로그와 오류 문구에 남기지 않는다.
 */
@Component
public class EmbeddingClient {

    /** 무료 한도를 넘지 않도록 한 번에 보내는 글의 수와 호출 사이 간격을 제한한다. */
    static final int BATCH_SIZE = 20;
    private static final Duration PAUSE_BETWEEN_BATCHES = Duration.ofSeconds(2);
    private static final int MAX_ATTEMPTS = 5;
    private static final Duration FIRST_BACKOFF = Duration.ofSeconds(2);
    private static final Duration MAX_BACKOFF = Duration.ofSeconds(60);

    private static final Logger log = LoggerFactory.getLogger(EmbeddingClient.class);
    private static final String GEMINI_HOST_PREFIX = "https://generativelanguage.googleapis.com/";

    /** 다시 시도해도 소용없는 실패(키 오류, 잘못된 요청 등) */
    private static final class PermanentFailure extends RuntimeException {
        PermanentFailure(String message) {
            super(message);
        }
    }

    private final ObjectMapper objectMapper;
    // HTTP/1.1로 고정한다. 기본값(HTTP/2 업그레이드 시도)은 일부 프록시에서 원인 없는 502가 된다.
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10)).build();
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int dimensions;

    private volatile Boolean available;
    private volatile String unavailableReason;

    public EmbeddingClient(ObjectMapper objectMapper,
                           @Value("${rag.embedding.base-url:}") String baseUrl,
                           @Value("${rag.embedding.api-key:}") String apiKey,
                           @Value("${GEMINI_API_KEY:}") String geminiApiKey,
                           @Value("${rag.embedding.model}") String model,
                           @Value("${rag.embedding.dimensions}") int dimensions) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.strip().replaceAll("/+$", "");
        this.apiKey = !apiKey.isBlank() || !this.baseUrl.startsWith(GEMINI_HOST_PREFIX)
                ? apiKey.strip()
                : geminiApiKey.strip();
        this.model = model;
        this.dimensions = dimensions;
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
        if (apiKey.isEmpty()) {
            available = false;
            unavailableReason = "임베딩 API 키(EMBEDDING_API_KEY)가 설정되어 있지 않습니다.";
            return;
        }
        if (baseUrl.isEmpty()) {
            available = false;
            unavailableReason = "임베딩 서비스 주소(EMBEDDING_BASE_URL)가 설정되어 있지 않습니다.";
            return;
        }
        try {
            requestWithRetry(List.of("확인"));
            available = true;
            unavailableReason = null;
            log.info("임베딩 사용 가능: {} ({}차원)", model, dimensions);
        } catch (Exception e) {
            available = false;
            unavailableReason = e.getMessage();
            log.warn("임베딩을 쓸 수 없어 키워드 검색만 사용합니다: {}", e.getMessage());
        }
    }

    public String getModel() {
        return model;
    }

    public int getDimensions() {
        return dimensions;
    }

    public String getUnavailableReason() {
        return unavailableReason;
    }

    /**
     * 글 목록을 임베딩한다. BATCH_SIZE개씩 묶어 보내고 묶음 사이에 잠시 쉰다.
     * 한도 초과(429)와 서버 오류(5xx), 통신 오류는 대기 시간을 두 배씩 늘려 가며 다시 시도한다.
     */
    public List<float[]> embed(List<String> texts) {
        if (!available()) {
            throw new IllegalStateException("임베딩을 쓸 수 없습니다: " + unavailableReason);
        }
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += BATCH_SIZE) {
            if (from > 0) {
                sleep(PAUSE_BETWEEN_BATCHES);
            }
            vectors.addAll(requestWithRetry(texts.subList(from, Math.min(from + BATCH_SIZE, texts.size()))));
        }
        return vectors;
    }

    private List<float[]> requestWithRetry(List<String> texts) {
        Duration backoff = FIRST_BACKOFF;
        for (int attempt = 1; ; attempt++) {
            String failure;
            Duration wait = backoff;
            try {
                HttpResponse<String> response = send(texts);
                int status = response.statusCode();
                if (status == 200) {
                    return parse(response.body(), texts.size());
                }
                failure = "HTTP " + status + " " + errorMessage(response.body());
                if (status != 429 && status < 500) {
                    throw new PermanentFailure(failure);
                }
                // 서버가 기다릴 시간을 알려 주면 그만큼 기다린다.
                long retryAfter = response.headers().firstValue("Retry-After")
                        .filter(v -> v.matches("\\d+")).map(Long::parseLong).orElse(0L);
                if (retryAfter > 0) {
                    wait = Duration.ofSeconds(Math.min(retryAfter, MAX_BACKOFF.toSeconds()));
                }
            } catch (PermanentFailure e) {
                throw new IllegalStateException(e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("임베딩 호출이 중단됐습니다.");
            } catch (Exception e) {
                failure = "임베딩 서비스에 연결하지 못했습니다 (" + e.getClass().getSimpleName()
                        + (e.getMessage() == null ? "" : ": " + redact(e.getMessage())) + ")";
            }
            if (attempt == MAX_ATTEMPTS) {
                throw new IllegalStateException(failure + " (" + MAX_ATTEMPTS + "번 시도)");
            }
            log.warn("임베딩 호출 실패, {}초 뒤 다시 시도합니다 ({}/{}): {}",
                    wait.toSeconds(), attempt, MAX_ATTEMPTS, failure);
            sleep(wait);
            backoff = backoff.multipliedBy(2).compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff.multipliedBy(2);
        }
    }

    private HttpResponse<String> send(List<String> texts) throws Exception {
        String body = objectMapper.writeValueAsString(
                Map.of("model", model, "input", texts, "dimensions", dimensions));
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/embeddings"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private List<float[]> parse(String body, int expected) throws Exception {
        List<float[]> vectors = new ArrayList<>();
        for (JsonNode item : objectMapper.readTree(body).path("data")) {
            JsonNode values = item.path("embedding");
            if (values.size() < dimensions) {
                throw new PermanentFailure("모델 " + model + "이 " + values.size() + "차원 벡터를 돌려줬습니다. 설정은 "
                        + dimensions + "차원입니다.");
            }
            // 서비스가 차원 지정을 무시하고 더 긴 벡터를 주면 앞부분만 쓴다.
            // Gemini 임베딩은 앞부분만 잘라 써도 되도록(MRL) 학습된 모델이다.
            float[] vector = new float[dimensions];
            for (int i = 0; i < dimensions; i++) {
                vector[i] = (float) values.get(i).asDouble();
            }
            vectors.add(vector);
        }
        if (vectors.size() != expected) {
            throw new PermanentFailure("임베딩 " + expected + "개를 요청했는데 " + vectors.size() + "개를 받았습니다.");
        }
        return vectors;
    }

    /** 오류 응답에서 사람이 읽을 사유를 꺼낸다. JSON이 아니면 본문 앞부분을 그대로 보여 준다. */
    private String errorMessage(String body) {
        String text = body == null ? "" : body.strip();
        try {
            JsonNode root = objectMapper.readTree(text);
            JsonNode error = (root.isArray() && !root.isEmpty() ? root.get(0) : root).path("error");
            if (error.path("message").isTextual()) {
                String code = error.path("status").asText(error.path("code").asText(""));
                text = (code.isEmpty() ? "" : code + ": ") + error.path("message").asText();
            } else if (error.isTextual()) {
                text = error.asText();
            }
        } catch (Exception ignored) {
            // JSON이 아닌 응답(프록시의 HTML 오류 페이지 등)
        }
        text = redact(text.replaceAll("\\s+", " "));
        if (text.isEmpty()) {
            return "(응답 본문 없음)";
        }
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }

    /** 어떤 경로로든 키가 문구에 섞여 나가지 않게 한다. */
    private String redact(String text) {
        return apiKey.isEmpty() ? text : text.replace(apiKey, "***");
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("임베딩 호출이 중단됐습니다.");
        }
    }

}
