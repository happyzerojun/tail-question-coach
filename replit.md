# SQLD 꼬리질문 학습 코치

SQLD, 정보처리기사 필기·실기 수험생 1인용 한국어 학습 웹앱(시험 선택은 쿠키). Claude가 기출 스타일 문제를 내고, 답과 이유를 채점한 뒤 꼬리질문을 최대 3단계까지 이어 간다. 오답노트, 주제별 정답률, 1·3·7일 간격 반복 복습을 제공한다.

## Run & Operate

- Workflow `artifacts/tail-question-coach: web` runs `mvn -q -Dmaven.repo.local=../../.cache/m2 spring-boot:run` (reads `PORT`)
- Compile check: `cd artifacts/tail-question-coach && mvn -q -Dmaven.repo.local=../../.cache/m2 compile`
- Templates and static files are served from `target/classes`; restart the workflow after changing them.
- Required env: `DATABASE_URL` (Replit Postgres), `AI_INTEGRATIONS_ANTHROPIC_BASE_URL` / `AI_INTEGRATIONS_ANTHROPIC_API_KEY` (set by Replit AI Integrations; no user API key), `EMBEDDING_API_KEY` (user's Gemini API key, optional)

## Stack

- Java 21, Spring Boot 3, Spring Data JPA, PostgreSQL, Thymeleaf + plain CSS, `anthropic-java` SDK
- These are required by the user. Do not replace them with Node/React.
- The pnpm workspace (`artifacts/api-server`, `lib/*`) is only the leftover scaffold with a health route; the app does not use it.

## Where things live

- `artifacts/tail-question-coach/README.md` — Korean design decisions (source of truth for the why)
- `artifacts/tail-question-coach/src/main/java/kr/sqldcoach` — `domain`, `coach` (Claude prompts and JSON validation), `service`, `web`, `rag` (chunking, retrieval, evaluation), `config` (schema and seed data)
- `artifacts/tail-question-coach/src/main/resources` — templates, `static/css/app.css`, `application.properties`

## Architecture decisions

- Claude is never called inside a DB transaction: claim state in a short transaction, call Claude with no transaction, save in a second short transaction.
- Duplicate submits are absorbed by conditional UPDATE claims plus unique constraints, not by UI alone.
- POST handlers only accept work and redirect; pages poll `/questions/{id}/state`.
- Schema is created by `ddl-auto=update`; `SchemaInitializer` handles what JPA cannot (extensions, `note_chunk` table and its HNSW/trigram indexes, dropping outdated constraints). Topics and default concept notes are seeded at startup.
- RAG: concept notes are chunked per paragraph and retrieved (pgvector + pg_trgm, RRF) for generation and grading. Embeddings come from the Gemini API OpenAI-compatible endpoint (`EMBEDDING_BASE_URL`, `EMBEDDING_MODEL=gemini-embedding-001`, `EMBEDDING_DIMENSIONS=1536`, secret `EMBEDDING_API_KEY`); Replit AI Integrations has no embeddings endpoint. Without the key the app falls back to keyword search. Embedding calls are batched, retried with backoff, and stay outside transactions.
- No authentication: single learner. Dates use Asia/Seoul.

## User preferences

- All screens and copy in Korean, no emojis.
- Do not publish; verify in the development preview only unless the user asks.

## Pointers

- See the `pnpm-workspace` skill only for the leftover scaffold packages
