# Code Review Agent

A code review agent built with [Google ADK](https://google.github.io/adk-docs/) (Agent Development Kit) for Java. It uses Gemini to analyze code for security, performance, style, and maintainability.

> Google Cloud credits are provided for this project. #AgenticArchitect #GoogleAntigravity

## Features

- **Security scanning** — SQL injection, XSS, hard-coded secrets, etc. (Java, Python, JavaScript/TypeScript)
- **Complexity analysis** — Cyclomatic complexity, method length, nesting
- **Style checks** — Formatting and style (e.g. Checkstyle, Flake8)
- **Code smells** — Long methods, magic numbers, TODOs, debug statements
- **Performance** — Nested loops, inefficient patterns
- **Test coverage** — Identifies untested paths
- **Dependency checks** — Known vulnerabilities (e.g. OWASP, pip-audit, npm audit)

Issues are categorized and tagged with severity (CRITICAL, HIGH, MEDIUM, LOW, INFO).

## Requirements

- Java 17+
- Maven
- `GOOGLE_API_KEY` (Gemini API key from [Google AI Studio](https://aistudio.google.com/app/apikey))

## Build

```bash
mvn compile
```

## Run

**CLI**

```bash
export GOOGLE_API_KEY="your-api-key"
mvn exec:java -Dexec.mainClass="online.adityajoshi.code_review_agent.AgentCliRunner"
```

Then type your message or prompt; type `quit` to exit.

**ADK Dev UI**

Run the app with the ADK dev server (e.g. via your IDE or the `google-adk-dev` entry point) to use the web UI and attach files for review. File attachments with missing MIME types are normalized automatically so Gemini accepts them.

```bash
export GOOGLE_API_KEY="your-api-key"
mvn compile exec:java \                                                             
    -Dexec.mainClass="com.google.adk.web.AdkWebServer" \
    -Dexec.args="--adk.agents.source-dir=target --server.port=8000 --spring.mvc.async.request-timeout=600000"
```
## Project layout

- `CodeReviewAgent.java` — Agent definition, tools, and before-model callback for file MIME handling
- `AgentCliRunner.java` — Simple CLI runner
- Tool result types — `SecurityScanResult`, `ComplexityResult`, `StyleCheckResult`, etc.

## License
MIT License.
