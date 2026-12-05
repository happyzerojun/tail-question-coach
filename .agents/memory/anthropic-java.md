---
name: Claude via Replit AI Integrations from Java
description: What worked for calling Anthropic through the Replit proxy with the anthropic-java SDK
---
- The anthropic-java SDK works against the Replit proxy by setting base URL and API key from the `AI_INTEGRATIONS_ANTHROPIC_*` env vars; plain non-streaming message calls succeeded.
- Model id is configured in `application.properties` (`coach.model`); check the ai-integrations-anthropic skill for supported ids before changing it.
- Question generation takes roughly 10-40 seconds, so anything user-facing must be asynchronous with polling.
