---
name: Embeddings and hybrid search state
description: Where embeddings come from in the coach app, what was measured, and traps hit along the way
---
Replit AI Integrations (OpenAI, Anthropic, Gemini, OpenRouter proxies) do not serve an embeddings endpoint. The app uses the user's own Gemini API key through Gemini's OpenAI-compatible endpoint, model `gemini-embedding-001` requested at 1536 dimensions (default is 3072; pgvector HNSW caps at 2000).

**Why:** the user asked for real hybrid search within a small credit budget and wants honest numbers, not tuned ones.

**How to apply:**
- Never fall back to another provider's key for the embedding endpoint; a wrong pairing would send that key to a third party.
- Evaluation (30 pairs, 90 chunks, 2026-12-05): vector beat hybrid, hybrid beat keyword. Do not tune RRF to this tiny self-written set without telling the user.
- Java `HttpClient` must be pinned to HTTP/1.1: its default h2c upgrade gets a bare 502 from the local Replit AI proxy.
- pg_trgm: `word_similarity` threshold 0.5 for Korean; the default 0.6 misses words with particles.
- Hibernate `ddl-auto=update` neither drops old constraints nor manages vector columns; a startup SQL runner does, including the dimension change.
