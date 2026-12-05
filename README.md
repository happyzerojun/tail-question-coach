# 꼬리질문 학습 코치

SQLD와 정보처리기사(필기·실기)를 준비하며 직접 쓰려고 만든 학습 웹앱입니다. 주제를 고르면 LLM이 기출 스타일 문제를 내고, 답과 이유를 채점한 뒤 "왜?"를 파고드는 꼬리질문을 3단계까지 이어 갑니다. 틀린 문제는 1일·3일·7일 간격으로 다시 풉니다.

실제 앱 코드는 [`artifacts/tail-question-coach`](artifacts/tail-question-coach)에 있고, 설계 결정과 측정 결과 전체는 [앱 README](artifacts/tail-question-coach/README.md)에 정리했습니다. 루트의 `lib`, `scripts`, `artifacts/api-server`, `artifacts/mockup-sandbox`는 Replit 작업 공간 템플릿이 만든 폴더입니다.

## 기술 스택

| 구분 | 사용 기술 |
| --- | --- |
| 백엔드 | Java 21, Spring Boot 3, Spring Data JPA |
| DB | PostgreSQL, pgvector(HNSW), pg_trgm(GIN) |
| 화면 | Thymeleaf, 모바일 우선 CSS |
| AI | Anthropic Claude(출제·채점), Gemini `gemini-embedding-001`(임베딩, 1536차원) |

## 핵심 설계

- **LLM 호출을 DB 트랜잭션 밖에 둠**: 답 저장(짧은 트랜잭션) → LLM 호출(트랜잭션 없음) → 결과 저장(짧은 트랜잭션). 10~40초 걸리는 외부 호출 동안 커넥션과 락을 잡지 않고, 호출이 실패해도 사용자가 쓴 답은 남습니다. `open-in-view=false`.
- **연타해도 채점은 한 번**: 조건부 UPDATE(`WHERE status='AWAITING'`)로 선점하고, 저장 시 상태를 다시 확인하고, `(question_id, round_no, step)` 유니크 제약으로 한 번 더 막습니다. 같은 답안을 동시에 5번 보내 채점 1건만 저장되는 것을 확인했습니다.
- **혼합 검색 RAG**: 직접 쓴 개념 노트 44개(조각 90개)를 벡터 검색과 트라이그램 키워드 검색으로 찾고 RRF로 순위를 합칩니다. 화면에 "출제 근거", "채점 근거"로 실제 사용한 조각을 보여 줍니다.
- **응답 검증**: LLM 응답은 JSON으로 받아 보기 개수, 정답 번호 범위, 요약 줄 수를 서버에서 검증합니다. 4지선다 정답 여부는 서버가 번호를 비교해 정합니다.

## 검색 평가 (30문항, 조각 90개)

| 검색 방식 | Recall@5 | MRR |
| --- | --- | --- |
| 벡터만 | 0.967 | 0.933 |
| 키워드만 (pg_trgm) | 0.867 | 0.756 |
| 혼합 (RRF) | 0.933 | 0.886 |

평가 질문을 노트와 다른 말로 써서 키워드 검색에 불리한 조건입니다. 실제 시험 지문에는 `ROLLUP` 같은 용어가 그대로 나오므로 혼합 검색을 유지했습니다. 해석과 한계는 앱 README의 "평가 결과"에 있습니다.

## 로컬 실행

필요한 것: Java 21, Maven, Docker

```bash
cd artifacts/tail-question-coach
docker compose up -d                  # PostgreSQL 16 + pgvector (포트 5433)
cp .env.example .env                  # 키는 선택. 비워 둬도 서버는 뜹니다
set -a; source .env; set +a
mvn spring-boot:run
```

http://localhost:8080 에서 확인합니다. 키에 따라 켜지는 기능이 다릅니다.

| `.env`에 넣은 키 | 동작 |
| --- | --- |
| 없음 | 개념 노트 보기, 키워드 검색. 출제를 누르면 키가 없다는 안내가 나옵니다 |
| `ANTHROPIC_API_KEY` | 출제, 채점, 꼬리질문까지 전체 |
| `EMBEDDING_API_KEY` (Gemini) 추가 | 벡터 검색이 켜져 혼합 검색(RRF)으로 근거를 찾습니다 |

확장(vector, pg_trgm), 테이블, 개념 노트 44개는 앱이 시작할 때 만듭니다. Replit에서는 `AI_INTEGRATIONS_ANTHROPIC_*` 변수로 같은 코드가 동작합니다.
