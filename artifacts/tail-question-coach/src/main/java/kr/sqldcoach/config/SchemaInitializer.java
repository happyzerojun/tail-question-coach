package kr.sqldcoach.config;

import java.util.List;
import kr.sqldcoach.rag.EmbeddingClient;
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

    private final JdbcTemplate jdbc;

    public SchemaInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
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
                )""".formatted(EmbeddingClient.DIMENSIONS),
                // FK 인덱스 (note_id는 위의 유니크 인덱스가 겸한다)
                "create index if not exists idx_note_chunk_topic on note_chunk (topic_id)",
                // 벡터 검색용 HNSW 인덱스 (코사인 거리)
                "create index if not exists idx_note_chunk_embedding on note_chunk using hnsw (embedding vector_cosine_ops)",
                // 키워드 검색용 트라이그램 인덱스
                "create index if not exists idx_note_chunk_trgm on note_chunk using gin (search_text gin_trgm_ops)",
                // 주제 이름은 이제 시험 안에서만 유일하다. SQLD만 있던 때의 '이름 유일' 제약을 없앤다.
                "alter table topic drop constraint if exists ukmbunn9erv8nmf5lk1r2nu0nex",
                // 문제 유형에 주관식이 추가됐다. 예전 값 목록으로 만들어진 CHECK 제약을 없앤다.
                "alter table question drop constraint if exists question_type_check"
        ).forEach(jdbc::execute);
    }
}
