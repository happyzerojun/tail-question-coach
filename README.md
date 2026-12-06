<div align="center">
  <h1>📝 꼬리질문 학습 코치</h1>
  <p><a href="https://github.com/happyzerojun/tail-question-coach/actions/workflows/ci.yml"><img src="https://github.com/happyzerojun/tail-question-coach/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a></p>
  <p><strong>SQLD·정보처리기사 기출 스타일 문제를 내고, 채점한 뒤 "왜?"를 3단계까지 파고드는 학습 웹앱</strong></p>
  <p>📚 개념 노트 44개(조각 90개) 혼합 검색 RAG &nbsp;·&nbsp; 🔎 검색 평가 30문항, 3가지 방식 비교</p>
</div>

SQLD와 정보처리기사(필기·실기)를 준비하며 직접 쓰려고 만들었어요. 틀린 문제는 1일·3일·7일 간격으로 다시 풀어요.

실제 앱 코드는 [`artifacts/tail-question-coach`](artifacts/tail-question-coach)에 있고, 설계 결정과 측정 결과 전체는 [앱 README](artifacts/tail-question-coach/README.md)에 정리했어요. 루트의 `lib`, `scripts`, `artifacts/api-server`, `artifacts/mockup-sandbox`는 Replit 작업 공간 템플릿이 만든 폴더예요.

## 🎯 한눈에 보기

| 문제 | 해결 | 증거 |
|---|---|---|
| 10~40초 걸리는 LLM 호출 동안 **DB 커넥션·락을 잡는다** | 답 저장(짧은 트랜잭션) → LLM 호출(트랜잭션 없음) → 결과 저장(짧은 트랜잭션), `open-in-view=false` | 호출이 실패해도 사용자가 쓴 답은 남음 |
| 버튼을 연타하면 **채점이 여러 번** 저장된다 | 조건부 UPDATE(`WHERE status='AWAITING'`) 선점 + 저장 시 상태 재확인 + `(question_id, round_no, step)` 유니크 제약 | 같은 답안 동시 5번 → 채점 1건 |
| LLM이 **근거 없이** 문제를 내고 채점한다 | 직접 쓴 개념 노트를 벡터 + 트라이그램 키워드로 찾아 RRF로 합치고, 실제로 쓴 조각을 "출제 근거·채점 근거"로 표시 | 혼합 검색 Recall@5 0.933 (30문항) |
| LLM 응답 형식이 **틀린다** | JSON으로 받아 보기 개수·정답 번호 범위·요약 줄 수를 서버가 검증, 4지선다 정답은 서버가 번호로 판정 | – |

## 💻 Tech Stack

| 구분 | 기술 |
|---|---|
| **Backend** | ![Java 21](https://img.shields.io/badge/Java_21-007396?style=flat&logo=openjdk&logoColor=white) ![Spring Boot 3.5](https://img.shields.io/badge/Spring_Boot_3.5-6DB33F?style=flat&logo=springboot&logoColor=white) ![Spring Data JPA](https://img.shields.io/badge/Spring_Data_JPA-6DB33F?style=flat&logo=spring&logoColor=white) ![Maven](https://img.shields.io/badge/Maven-C71A36?style=flat&logo=apachemaven&logoColor=white) |
| **Database** | ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=flat&logo=postgresql&logoColor=white) ![pgvector HNSW](https://img.shields.io/badge/pgvector_HNSW-4169E1?style=flat&logo=postgresql&logoColor=white) ![pg_trgm GIN](https://img.shields.io/badge/pg__trgm_GIN-4169E1?style=flat&logo=postgresql&logoColor=white) |
| **AI** | ![Claude](https://img.shields.io/badge/Claude_출제·채점-D97757?style=flat&logo=anthropic&logoColor=white) ![Gemini Embedding](https://img.shields.io/badge/gemini--embedding--001_1536d-8E75B2?style=flat&logo=googlegemini&logoColor=white) |
| **Frontend** | ![Thymeleaf](https://img.shields.io/badge/Thymeleaf-005F0F?style=flat&logo=thymeleaf&logoColor=white) (모바일 우선 CSS, 프런트엔드 빌드 없음) |

## 🏗 핵심 설계

- **LLM 호출을 DB 트랜잭션 밖에 둠**: 답 저장(짧은 트랜잭션) → LLM 호출(트랜잭션 없음) → 결과 저장(짧은 트랜잭션). 10~40초 걸리는 외부 호출 동안 커넥션과 락을 잡지 않고, 호출이 실패해도 사용자가 쓴 답은 남습니다. `open-in-view=false`.
- **연타해도 채점은 한 번**: 조건부 UPDATE(`WHERE status='AWAITING'`)로 선점하고, 저장 시 상태를 다시 확인하고, `(question_id, round_no, step)` 유니크 제약으로 한 번 더 막습니다. 같은 답안을 동시에 5번 보내 채점 1건만 저장되는 것을 확인했습니다.
- **혼합 검색 RAG**: 직접 쓴 개념 노트 44개(조각 90개)를 벡터 검색과 트라이그램 키워드 검색으로 찾고 RRF로 순위를 합칩니다. 화면에 "출제 근거", "채점 근거"로 실제 사용한 조각을 보여 줍니다.
- **응답 검증**: LLM 응답은 JSON으로 받아 보기 개수, 정답 번호 범위, 요약 줄 수를 서버에서 검증합니다. 4지선다 정답 여부는 서버가 번호를 비교해 정합니다.

## 🔎 검색 평가 (30문항, 조각 90개)

| 검색 방식 | Recall@5 | MRR |
| --- | --- | --- |
| 벡터만 | 0.967 | 0.933 |
| 키워드만 (pg_trgm) | 0.867 | 0.756 |
| 혼합 (RRF) | 0.933 | 0.886 |

평가 질문을 노트와 다른 말로 써서 키워드 검색에 불리한 조건입니다. 실제 시험 지문에는 `ROLLUP` 같은 용어가 그대로 나오므로 혼합 검색을 유지했습니다. 해석과 한계는 앱 README의 "평가 결과"에 있습니다.

## ✨ 화면

**▶ 내레이션 시연 영상 (65초, 목소리·배경음 포함)** 키 없이 되는 범위: 개념 노트와 검색 평가 실행

https://github.com/user-attachments/assets/0a29c3aa-2585-4569-ba24-5b02f1829a36

<sub>재생이 안 되면 [영상 파일](docs/demo/narrated.mp4)을 열어 주세요.</sub>

<details><summary>GIF로 보기</summary>

![시연 GIF](docs/demo/demo.gif)

</details>

> 출제·채점·꼬리질문 화면은 Claude API 키가 필요해서 이 영상에는 없어요.

## 🚀 실행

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

자동 테스트는 아직 없어요. GitHub Actions는 컴파일과 패키징(`mvn -DskipTests package`)만 확인해요.
