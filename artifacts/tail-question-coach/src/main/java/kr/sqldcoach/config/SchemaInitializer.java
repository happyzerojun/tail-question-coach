package kr.sqldcoach.config;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * JPA가 만들지 못하는 스키마를 맞춘다: 확장(pgvector, pg_trgm), 문서 조각 테이블과 그 인덱스,
 * 그리고 예전 버전이 만든 제약 중 지금 모델과 맞지 않는 것의 제거. 여러 번 실행해도 결과가 같다.
 */
@Component
@Order(0)
public class SchemaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaInitializer.class);
    /** pgvector의 HNSW 인덱스가 지원하는 최대 차원 */
    private static final int HNSW_MAX_DIMENSIONS = 2000;

    private final JdbcTemplate jdbc;
    private final int dimensions;

    public SchemaInitializer(JdbcTemplate jdbc, @Value("${rag.embedding.dimensions}") int dimensions) {
        if (dimensions < 1 || dimensions > HNSW_MAX_DIMENSIONS) {
            throw new IllegalArgumentException("임베딩 차원은 1~" + HNSW_MAX_DIMENSIONS + " 사이여야 합니다: " + dimensions);
        }
        this.jdbc = jdbc;
        this.dimensions = dimensions;
    }

    @Override
    public void run(ApplicationArguments args) {
        List.of(
                "create extension if not exists vector",
                "create extension if not exists pg_trgm",
                """
                create table if not exists note_chunk (
                    id          bigserial primary key,
                    note_id     bigint not null references knowledge_note(id) on delete cascade,
                    topic_id    bigint not null references topic(id),
                    exam        varchar(30) not null,
                    chunk_no    int not null,
                    content     text not null,
                    search_text text not null,
                    embedding   vector(%d),
                    created_at  timestamptz not null default now(),
                    constraint uq_note_chunk_note_no unique (note_id, chunk_no)
                )""".formatted(dimensions),
                // FK 인덱스 (note_id는 위의 유니크 인덱스가 겸한다)
                "create index if not exists idx_note_chunk_topic on note_chunk (topic_id)",
                // 벡터 검색용 HNSW 인덱스 (코사인 거리)
                "create index if not exists idx_note_chunk_embedding on note_chunk using hnsw (embedding vector_cosine_ops)",
                // 키워드 검색용 트라이그램 인덱스
                "create index if not exists idx_note_chunk_trgm on note_chunk using gin (search_text gin_trgm_ops)",
                // 주제 이름은 이제 시험 안에서만 유일하다. SQLD만 있던 때의 '이름 유일' 제약을 없앤다.
                "alter table topic drop constraint if exists ukmbunn9erv8nmf5lk1r2nu0nex",
                // 문제 유형에 주관식이 추가됐다. 예전 값 목록으로 만들어진 CHECK 제약을 없앤다.
                "alter table question drop constraint if exists question_type_check",
                // 공개 데모의 하루 AI 호출 수 (DailyLlmQuota). 날짜당 한 행.
                """
                create table if not exists llm_daily_usage (
                    usage_date date primary key,
                    calls      int  not null check (calls >= 0)
                )"""
        ).forEach(jdbc::execute);
        migrateEmbeddingDimensions();
    }

    /**
     * 임베딩 모델을 바꿔 차원이 달라졌으면 벡터 컬럼과 HNSW 인덱스를 새 차원으로 다시 만든다.
     * 차원이 다른 벡터는 서로 비교할 수 없으므로 기존 벡터는 지운다. 그 뒤 전체 다시 색인이 필요하다.
     */
    private void migrateEmbeddingDimensions() {
        Integer current = jdbc.queryForObject("""
                select atttypmod from pg_attribute
                 where attrelid = 'note_chunk'::regclass and attname = 'embedding'
                """, Integer.class);
        if (current != null && current == dimensions) {
            return;
        }
        log.warn("임베딩 차원을 {}에서 {}(으)로 바꿉니다. 기존 벡터는 지워지므로 전체 다시 색인이 필요합니다.",
                current, dimensions);
        List.of(
                "drop index if exists idx_note_chunk_embedding",
                "alter table note_chunk alter column embedding type vector(" + dimensions + ") using null",
                "create index idx_note_chunk_embedding on note_chunk using hnsw (embedding vector_cosine_ops)",
                "update knowledge_note set embedded = false"
        ).forEach(jdbc::execute);
    }
}
