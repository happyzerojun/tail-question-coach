package kr.sqldcoach.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import kr.sqldcoach.domain.Evidence;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.rag.ChunkStore.Hit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 개념 노트 검색. 벡터 검색과 키워드 검색의 순위를 RRF(Reciprocal Rank Fusion)로 합친다.
 * 질의 임베딩이라는 외부 호출이 들어 있으므로 이 클래스의 메서드는 트랜잭션 밖에서 호출한다.
 */
@Component
public class Retriever {

    public enum Mode {
        VECTOR("벡터"), KEYWORD("키워드"), HYBRID("혼합");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    /** RRF 상수. 순위 r인 문서의 점수는 1 / (RRF_K + r) */
    static final int RRF_K = 60;
    /** 방식별로 가져와서 합칠 후보 수 */
    static final int CANDIDATES = 20;
    /** 프롬프트에 넣는 조각 수 */
    static final int EVIDENCE_COUNT = 3;
    private static final int MAX_TERMS = 30;

    private static final Logger log = LoggerFactory.getLogger(Retriever.class);

    private final ChunkStore chunks;
    private final EmbeddingClient embeddings;

    public Retriever(ChunkStore chunks, EmbeddingClient embeddings) {
        this.chunks = chunks;
        this.embeddings = embeddings;
    }

    /** @param exam null이면 모든 시험의 노트에서 찾는다. */
    public List<Hit> search(Mode mode, Exam exam, String query, int limit) {
        boolean needsVector = mode == Mode.VECTOR || (mode == Mode.HYBRID && embeddings.available());
        return search(mode, exam, query, needsVector ? embeddings.embed(List.of(query)).get(0) : null, limit);
    }

    /**
     * 질의 벡터를 이미 구해 둔 경우의 검색. 평가처럼 같은 질문을 여러 방식으로 찾을 때 임베딩 호출을 아낀다.
     *
     * @param queryVector null이면 혼합 방식은 키워드 검색만으로 동작한다.
     */
    public List<Hit> search(Mode mode, Exam exam, String query, float[] queryVector, int limit) {
        return switch (mode) {
            case KEYWORD -> chunks.keywordSearch(exam, terms(query), limit);
            case VECTOR -> chunks.vectorSearch(exam, queryVector, limit);
            case HYBRID -> queryVector == null
                    ? chunks.keywordSearch(exam, terms(query), limit)
                    : fuse(List.of(chunks.vectorSearch(exam, queryVector, CANDIDATES),
                            chunks.keywordSearch(exam, terms(query), CANDIDATES)), limit);
        };
    }

    /** 순위 결합: 각 목록에서의 순위만 쓰므로 점수 단위가 다른 두 검색을 그대로 합칠 수 있다. */
    static List<Hit> fuse(List<List<Hit>> rankings, int limit) {
        Map<Long, Double> scores = new LinkedHashMap<>();
        Map<Long, Hit> byId = new LinkedHashMap<>();
        for (List<Hit> ranking : rankings) {
            for (int i = 0; i < ranking.size(); i++) {
                Hit hit = ranking.get(i);
                scores.merge(hit.chunkId(), 1.0 / (RRF_K + i + 1), Double::sum);
                byId.putIfAbsent(hit.chunkId(), hit);
            }
        }
        return scores.entrySet().stream()
                .sorted(Map.Entry.<Long, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(limit)
                .map(e -> {
                    Hit h = byId.get(e.getKey());
                    return new Hit(h.chunkId(), h.noteId(), h.chunkNo(), h.noteTitle(), h.topicName(),
                            h.content(), e.getValue());
                })
                .toList();
    }

    /** 질의를 낱말로 나눈다. 한 글자 낱말은 트라이그램 검색에서 잡음만 되므로 뺀다. */
    static List<String> terms(String query) {
        Set<String> terms = new LinkedHashSet<>();
        for (String term : query.toLowerCase().split("[^\\p{L}\\p{N}_]+")) {
            if (term.length() >= 2) {
                terms.add(term);
            }
            if (terms.size() == MAX_TERMS) {
                break;
            }
        }
        return new ArrayList<>(terms);
    }

    /**
     * 출제·채점 프롬프트에 넣을 근거 조각을 찾는다.
     * 검색이 실패해도 출제와 채점은 계속되어야 하므로 빈 목록을 돌려준다.
     */
    public List<Evidence> evidence(Exam exam, String query) {
        try {
            float[] vector = null;
            if (embeddings.available()) {
                try {
                    vector = embeddings.embed(List.of(query)).get(0);
                } catch (Exception e) {
                    // 한도 초과 등으로 질의 임베딩에 실패하면 이번 검색만 키워드로 한다.
                    log.warn("질의 임베딩 실패, 키워드 검색으로 대신합니다: {}", e.getMessage());
                }
            }
            String method = vector != null ? Mode.HYBRID.getLabel() : Mode.KEYWORD.getLabel();
            return search(Mode.HYBRID, exam, query, vector, EVIDENCE_COUNT).stream()
                    .map(h -> new Evidence(h.noteId(), h.noteTitle(), h.topicName(), h.chunkNo(), h.content(), method))
                    .toList();
        } catch (Exception e) {
            log.warn("개념 노트 검색 실패, 근거 없이 진행합니다: {}", e.getMessage());
            return List.of();
        }
    }

    /** Claude가 실제로 근거로 삼았다고 답한 조각만 남긴다. 번호를 돌려주지 않았으면 넣은 조각을 모두 남긴다. */
    public static List<Evidence> used(List<Evidence> evidence, List<Integer> usedNumbers) {
        if (usedNumbers == null) {
            return evidence;
        }
        List<Evidence> used = new ArrayList<>();
        for (int i = 0; i < evidence.size(); i++) {
            if (usedNumbers.contains(i + 1)) {
                used.add(evidence.get(i));
            }
        }
        return used;
    }
}
