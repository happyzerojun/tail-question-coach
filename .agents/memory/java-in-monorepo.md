---
name: Java app in the pnpm monorepo
description: Environment quirks for running a Maven/Spring Boot artifact inside the Replit pnpm workspace
---
- Keep the Maven local repository inside the workspace (`.cache/m2`, git-ignored) and pass `-Dmaven.repo.local` on every mvn command.
  **Why:** the default `~/.m2` is outside the workspace and can be lost on sandbox restart, forcing a full re-download.
- A `kind = "web"` artifact accepts a non-static production service (build args `mvn ... package`, run args `java -jar ...`, `PORT` env); validation passed with that shape.
- Spring Boot without devtools serves templates and static files from `target/classes`.
  **How to apply:** restart the web workflow after any template/CSS/JS edit before taking screenshots.
- The preview proxy is an iframe: disable URL session tracking (cookie only, SameSite=None, Secure) or redirects get `;jsessionid=` appended.
