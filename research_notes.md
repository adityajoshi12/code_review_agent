# Code Review Agent - Codebase Research Notes

This repository contains a **Code Review Agent** built using the **Google ADK** (Agent Development Kit) for Java. The agent utilizes the Gemini model (defaulting to `gemini-2.5-flash`) to analyze code files for security vulnerabilities, style issues, complexity metrics, performance patterns, code smells, test coverage, and dependency vulnerabilities.

## Project Overview & Layout

The project is structured as a standard Maven project containing:
- `pom.xml`: Configuration and dependency manager.
- `src/main/java/online/adityajoshi/code_review_agent/`:
  - [CodeReviewAgent.java](file:///Users/adityajoshi/development/code_review_agent/src/main/java/online/adityajoshi/code_review_agent/CodeReviewAgent.java): The main agent definition, system instructions, and tool implementations.
  - [AgentCliRunner.java](file:///Users/adityajoshi/development/code_review_agent/src/main/java/online/adityajoshi/code_review_agent/AgentCliRunner.java): A CLI tool to interactively run the agent.
  - **Result POJOs**: Data structures returned by tools (e.g., `SecurityScanResult`, `ComplexityResult`, etc.) containing finding details like type, severity, description, line number, and recommendations.

---

## Agent Configuration

The agent is initialized in [CodeReviewAgent.java](file:///Users/adityajoshi/development/code_review_agent/src/main/java/online/adityajoshi/code_review_agent/CodeReviewAgent.java#L80-L119) with:
- **Model**: `gemini-2.5-flash`
- **System Instructions**: Instructs the agent to scan security, analyze complexity, check style, detect code smells, analyze performance, review test coverage, and check dependencies.
- **MIME Type Handling**: A `beforeModelCallbackSync` callback (`fixFileMimeTypesBeforeModel`) is registered to normalize empty or missing MIME types of attached files to `text/plain` so that Gemini does not reject them.

---

## Exposed Tools & Implementation Status

The agent exposes several tools defined as static methods with `@Schema` annotations in [CodeReviewAgent.java](file:///Users/adityajoshi/development/code_review_agent/src/main/java/online/adityajoshi/code_review_agent/CodeReviewAgent.java):

| Tool Method | Description | Implementation Status / Details |
| :--- | :--- | :--- |
| `runSecurityScan` | Scans for SQL injection, hard-coded passwords, weak random, and command injection. | Fully implemented. Built-in regex scanner for Java, Python, and JS/TS. Integrates Bandit CLI JSON output for Python. SpotBugs remains bypassed due to JDK 26 incompatibility with ASM. |
| `analyzeCodeComplexity` | Calculates cyclomatic complexity per method and method length. | Simplified token counter looking for decision points (`if`, `else`, `for`, `while`, `case`, `catch`, `&&`, `||`). Supports Java and Python. |
| `checkCodeStyle` | Checks style violations, formatting, and naming. | Fully implemented. Runs Checkstyle programmatically via Java classloader and runs Flake8 CLI for Python. |
| `analyzeTestCoverage` | Analyzes test coverage and missing paths. | Stub for `JaCoCo` (Java). Currently returns `0.0%` coverage. |
| `checkDependencyVulnerabilities` | Identifies dependency vulnerabilities (CVEs). | Fully implemented. Runs OWASP Dependency Check (`pom.xml`), pip-audit (`requirements.txt`), and npm audit (`package.json`) in subprocesses and parses their JSON reports. |
| `detectCodeSmells` | Detects long methods, magic numbers, TODOs, debug statements, and commented-out code. | Pattern-based checks. |
| `analyzePerformancePatterns` | Analyzes inefficient patterns (loops, string concatenations, etc.). | Detects nested loops, string concatenation in loops (Java), and `range(len())` usage (Python). |
| `scanDirectory` | Scans an entire directory tree recursively, identifying all source files and dependency manifests, executing all checks, and aggregating findings. | Fully implemented. Walks directory paths (filtering out target, node_modules, etc.), performs security, style, smell, performance, and dependency checks for each source file found. |
| `applyCodeFix` | Applies an auto-fix recommendation to a source file at a specified line with safety checks. | Fully implemented. Validates line boundaries, verifies original content matches before performing the inline replacement, and saves the file. System instructions mandate the agent must seek user approval before invoking. |
| `getFileContent` | Reads the content of a file, returning specified line ranges (1-indexed) prefixed with line numbers. | Fully implemented. Validates file existence and line boundaries, constructs a formatted representation of lines, and returns the contents. Enables the agent to inspect source code snippets without asking the user. |

---

## Running the Agent

### Command Line Interface (CLI)
The project includes a CLI runner [AgentCliRunner.java](file:///Users/adityajoshi/development/code_review_agent/src/main/java/online/adityajoshi/code_review_agent/AgentCliRunner.java) which:
1. Creates a local in-memory session using the ADK runner.
2. Prompts the user for input via a simple loop.
3. Sends the input to the agent and streams the response asynchronously.
