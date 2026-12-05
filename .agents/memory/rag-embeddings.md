---
name: Embeddings and hybrid search state
description: Why retrieval in the coach app is keyword-only and what was never exercised
---
Replit AI Integrations (OpenAI, Anthropic, Gemini, OpenRouter proxies) do not serve an embeddings endpoint (checked 2026-12-05: `POST /embeddings` returns INVALID_ENDPOINT).

**Why:** the user asked for pgvector + keyword hybrid with a keyword-only fallback and an honest report if embeddings are unavailable.

**How to apply:** do not claim vector or hybrid results; the vector path has never run with real embeddings. If the user supplies an embedding service, re-run the evaluation screen and replace the README table. Do not substitute a fake local embedding.

pg_trgm notes: `word_similarity` with threshold 0.5 works for Korean; the default 0.6 misses words with particles attached. Hibernate `ddl-auto=update` neither drops old unique/check constraints nor creates vector columns, so those are handled in a startup SQL runner.
