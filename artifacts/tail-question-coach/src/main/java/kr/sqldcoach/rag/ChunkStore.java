package kr.sqldcoach.rag;

import java.sql.ResultSet;
import java.util.List;
import kr.sqldcoach.domain.Exam;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * 문서 조각 테이블(note_chunk). 벡터 타입과 트라이그램 연산자를 쓰기 때문에 JPA 대신 SQL로 다룬다.
 * 인덱스: embedding에 HNSW(코사인), search_text에 GIN(pg_trgm), FK(note_id, topic_id)에 B-Tree.
 */
@Repository
public class ChunkStore {

    /** 검색된 조각 하나 */
    public record Hit(long chunkId, long noteId, int chunkNo, String noteTitle, String topicName,
                      String content, double score) {
    }

    private static final String SELECT = """
            select c.id, c.note_id, c.chunk_no, c.content, n.title, t.name as topic_name, s.score
              from (%s) s
              join note_chunk c on c.id = s.id
              join knowledge_note n on n.id = c.note_id
              join topic t on t.id = c.topic_id
             order by s.score desc, c.id
            """;

    private static final RowMapper<Hit> HIT = (ResultSet rs, int row) -> new Hit(
            rs.getLong("id"), rs.getLong("note_id"), rs.getInt("chunk_no"), rs.getString("title"),
            rs.getString("topic_name"), rs.getString("content"), rs.getDouble("score"));

    private final JdbcTemplate jdbc;

    public ChunkStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 노트의 조각을 통째로 바꾼다. vectors가 null이면 벡터 없이(키워드 검색 전용으로) 저장한다. */
    @Transactional
    public void replace(long noteId, long topicId, Exam exam, String topicName, String title,
                        List<String> chunks, List<float[]> vectors) {
        jdbc.update("delete from note_chunk where note_id = ?", noteId);
        for (int i = 0; i < chunks.size(); i++) {
            jdbc.update("""
                            insert into note_chunk (note_id, topic_id, exam, chunk_no, content, search_text, embedding)
                            values (?, ?, ?, ?, ?, ?, ?::vector)
                            """,
                    noteId, topicId, exam.name(), i + 1, chunks.get(i),
                    searchText(topicName, title, chunks.get(i)),
                    vectors == null ? null : toVectorLiteral(vectors.get(i)));
        }
    }

    /** 검색과 임베딩의 대상이 되는 글. 조각만으로는 무슨 주제인지 알 수 없어 주제와 노트 제목을 앞에 붙인다. */
    public static String searchText(String topicName, String title, String chunk) {
        return topicName + " " + title + "\n" + chunk;
    }

    /**
     * 키워드 검색. 질의의 낱말마다 조각과의 트라이그램 유사도(word_similarity)를 구해 더한다.
     * `<%` 연산자는 GIN(gin_trgm_ops) 인덱스를 쓴다. 한국어는 조사가 붙어 낱말이 그대로 일치하지 않으므로
     * 일치 기준(threshold)을 기본값 0.6보다 낮춘다.
     */
    @Transactional
    public List<Hit> keywordSearch(Exam exam, List<String> terms, int limit) {
        if (terms.isEmpty()) {
            return List.of();
        }
        jdbc.queryForObject("select set_config('pg_trgm.word_similarity_threshold', '0.5', true)", String.class);
        String inner = """
                select c.id, sum(word_similarity(q.term, c.search_text)) as score
                  from note_chunk c
                  join unnest(string_to_array(?, ' ')) as q(term) on q.term <% c.search_text
                 where (?::text is null or c.exam = ?)
                 group by c.id
                 order by score desc
                 limit ?
                """;
        String examName = exam == null ? null : exam.name();
        return jdbc.query(SELECT.formatted(inner), HIT, String.join(" ", terms), examName, examName, limit);
    }

    /** 벡터 검색. 코사인 거리(<=>)가 가까운 순서이며 HNSW 인덱스를 쓴다. */
    @Transactional(readOnly = true)
    public List<Hit> vectorSearch(Exam exam, float[] query, int limit) {
        String inner = """
                select c.id, 1 - (c.embedding <=> ?::vector) as score
                  from note_chunk c
                 where c.embedding is not null
                   and (?::text is null or c.exam = ?)
                 order by c.embedding <=> ?::vector
                 limit ?
                """;
        String literal = toVectorLiteral(query);
        String examName = exam == null ? null : exam.name();
        return jdbc.query(SELECT.formatted(inner), HIT, literal, examName, examName, literal, limit);
    }

    public List<String> chunksOf(long noteId) {
        return jdbc.queryForList("select content from note_chunk where note_id = ? order by chunk_no",
                String.class, noteId);
    }

    public long count() {
        return jdbc.queryForObject("select count(*) from note_chunk", Long.class);
    }

    public long countEmbedded() {
        return jdbc.queryForObject("select count(*) from note_chunk where embedding is not null", Long.class);
    }

    private static String toVectorLiteral(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 10).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(vector[i]);
        }
        return sb.append(']').toString();
    }

}
