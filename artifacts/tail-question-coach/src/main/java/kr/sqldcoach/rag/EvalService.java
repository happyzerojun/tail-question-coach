package kr.sqldcoach.rag;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import kr.sqldcoach.rag.ChunkStore.Hit;
import kr.sqldcoach.rag.Retriever.Mode;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * 검색 품질 평가. 평가 세트(knowledge/eval.txt)의 질문마다 정답 조각이 상위 5개 안에 몇 번째로 나오는지 보고
 * Recall@5와 MRR을 계산한다. 시험 구분 없이 전체 조각에서 찾는다.
 *
 * 파일 형식: "질문 | 정답 노트 제목 | 정답 조각에 들어 있는 구절"
 */
@Service
public class EvalService {

    public static final int K = 5;

    public record Item(String question, String noteTitle, String phrase) {

        boolean matches(Hit hit) {
            return hit.noteTitle().equals(noteTitle) && hit.content().contains(phrase);
        }
    }

    /** 방식 하나의 결과. available이 false면 측정하지 못한 것이다. */
    public record ModeResult(Mode mode, boolean available, int found, int total, double recall, double mrr) {
    }

    /** 질문 하나에서 방식별로 정답 조각이 나온 순위. 0이면 상위 5개 안에 없음, null이면 측정 못 함 */
    public record Row(Item item, Map<Mode, Integer> ranks) {
    }

    public record Report(List<ModeResult> modes, List<Row> rows, boolean embeddingAvailable) {
    }

    private final Retriever retriever;
    private final EmbeddingClient embeddings;

    public EvalService(Retriever retriever, EmbeddingClient embeddings) {
        this.retriever = retriever;
        this.embeddings = embeddings;
    }

    public Report run() {
        List<Item> items = items();
        boolean vectors = embeddings.available();
        // 질문 임베딩은 한 번만(묶음으로) 구해서 벡터·혼합 두 방식에 같이 쓴다.
        List<float[]> queryVectors = vectors
                ? embeddings.embed(items.stream().map(Item::question).toList())
                : null;
        List<Row> rows = items.stream().map(item -> new Row(item, new LinkedHashMap<>())).toList();
        List<ModeResult> results = new ArrayList<>();

        for (Mode mode : Mode.values()) {
            if (mode == Mode.VECTOR && !vectors) {
                rows.forEach(row -> row.ranks().put(mode, null));
                results.add(new ModeResult(mode, false, 0, items.size(), 0, 0));
                continue;
            }
            int found = 0;
            double reciprocalSum = 0;
            for (int n = 0; n < rows.size(); n++) {
                Row row = rows.get(n);
                List<Hit> hits = retriever.search(mode, null, row.item().question(),
                        queryVectors == null ? null : queryVectors.get(n), K);
                int rank = 0;
                for (int i = 0; i < hits.size(); i++) {
                    if (row.item().matches(hits.get(i))) {
                        rank = i + 1;
                        break;
                    }
                }
                row.ranks().put(mode, rank);
                if (rank > 0) {
                    found++;
                    reciprocalSum += 1.0 / rank;
                }
            }
            results.add(new ModeResult(mode, true, found, items.size(),
                    (double) found / items.size(), reciprocalSum / items.size()));
        }
        return new Report(results, rows, vectors);
    }

    public List<Item> items() {
        try {
            String text = new ClassPathResource("knowledge/eval.txt").getContentAsString(StandardCharsets.UTF_8);
            List<Item> items = new ArrayList<>();
            for (String line : text.split("\n")) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\\|");
                items.add(new Item(parts[0].trim(), parts[1].trim(), parts[2].trim()));
            }
            return items;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
