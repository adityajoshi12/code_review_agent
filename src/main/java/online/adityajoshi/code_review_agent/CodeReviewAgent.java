package online.adityajoshi.code_review_agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.adk.agents.BaseAgent;
import com.google.adk.agents.CallbackContext;
import com.google.adk.agents.LlmAgent;
import com.google.adk.models.LlmRequest;
import com.google.adk.models.LlmResponse;
import com.google.adk.tools.Annotations.Schema;
import com.google.adk.tools.FunctionTool;
import com.google.genai.types.Blob;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import com.puppycrawl.tools.checkstyle.Checker;
import com.puppycrawl.tools.checkstyle.ConfigurationLoader;
import com.puppycrawl.tools.checkstyle.PropertiesExpander;
import com.puppycrawl.tools.checkstyle.api.AuditEvent;
import com.puppycrawl.tools.checkstyle.api.AuditListener;
import com.puppycrawl.tools.checkstyle.api.Configuration;
import com.puppycrawl.tools.checkstyle.api.SeverityLevel;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.Collectors;

/**
 *
 * Code Review Agent using Google ADK for Java Performs comprehensive code analysis including
 * security, performance, and best practices
 */
public class CodeReviewAgent {

    /** Fallback MIME type when ADK UI sends a file with missing/empty MIME type (Gemini rejects empty). */
    private static final String FALLBACK_MIME_TYPE = "text/plain";

    // ============================================================================
    // AGENT CONFIGURATION
    // ============================================================================

    public static BaseAgent ROOT_AGENT = initAgent();

    private static Optional<LlmResponse> fixFileMimeTypesBeforeModel(
            CallbackContext callbackContext, LlmRequest.Builder llmRequestBuilder) {
        LlmRequest request = llmRequestBuilder.build();
        List<Content> contents = request.contents();
        if (contents == null || contents.isEmpty()) {
            return Optional.empty();
        }
        List<Content> fixedContents = new ArrayList<>();
        for (Content content : contents) {
            fixedContents.add(fixContentPartsMimeTypes(content));
        }
        llmRequestBuilder.contents(fixedContents);
        return Optional.empty();
    }

    private static Content fixContentPartsMimeTypes(Content content) {
        Optional<List<Part>> partsOpt = content.parts();
        if (partsOpt.isEmpty()) {
            return content;
        }
        List<Part> parts = partsOpt.get();
        List<Part> fixedParts = new ArrayList<>();
        boolean changed = false;
        for (Part part : parts) {
            if (part.inlineData().isPresent()) {
                Blob blob = part.inlineData().get();
                String mimeType = blob.mimeType().orElse("").trim();
                if (mimeType.isEmpty()) {
                    byte[] data = blob.data().orElse(new byte[0]);
                    fixedParts.add(Part.fromBytes(data, FALLBACK_MIME_TYPE));
                    changed = true;
                } else {
                    fixedParts.add(part);
                }
            } else {
                fixedParts.add(part);
            }
        }
        if (!changed) {
            return content;
        }
        return content.toBuilder().parts(fixedParts).build();
    }

    private static String getModelFromEnv() {
        String envModel = System.getenv("GEMINI_MODEL");
        if (envModel != null && !envModel.trim().isEmpty()) {
            return envModel.trim();
        }
        return "gemini-2.5-flash";
    }

    private static BaseAgent initAgent() {
        return LlmAgent.builder()
                .name("code-review-agent")
                .description(
                        "Expert code review agent that analyzes code for security, performance, and quality issues")
                .instruction(
                        """
                                You are an expert code reviewer with deep knowledge of software engineering best practices,
                                security vulnerabilities, and performance optimization.
                                
                                Your responsibilities:
                                1. Run comprehensive security scans to identify vulnerabilities
                                2. Analyze code complexity and detect overly complex functions
                                3. Check code style and formatting issues
                                4. Detect code smells and anti-patterns
                                5. Analyze performance issues and inefficiencies
                                6. Review test coverage
                                7. Check dependencies for known vulnerabilities
                                
                                For each issue found:
                                - Categorize it (security, performance, best_practices, maintainability, etc.)
                                - Assign severity (CRITICAL, HIGH, MEDIUM, LOW, INFO)
                                - Provide clear explanation with line numbers
                                - Suggest specific improvements with code examples
                                
                                AUTO-FIX CONSTRAINTS:
                                If you want to fix an issue found in the code, you MUST FIRST ask the user for confirmation and obtain their explicit approval (e.g. 'I can fix the SQL injection on line 12. Should I apply this fix?').
                                ONLY call the `applyCodeFix` tool if the user replies approvingly (e.g. 'Yes', 'Go ahead', 'Fix it'). Never auto-fix code silently.
                                
                                Be constructive and educational. Prioritize critical and high severity issues.
                                Always use available tools to perform thorough analysis before providing recommendations.
                                """)
                .model(getModelFromEnv())
                .tools(
                        FunctionTool.create(CodeReviewAgent.class, "runSecurityScan"),
                        FunctionTool.create(CodeReviewAgent.class, "analyzeCodeComplexity"),
                        FunctionTool.create(CodeReviewAgent.class, "checkCodeStyle"),
                        FunctionTool.create(CodeReviewAgent.class, "analyzeTestCoverage"),
                        FunctionTool.create(CodeReviewAgent.class, "checkDependencyVulnerabilities"),
                        FunctionTool.create(CodeReviewAgent.class, "detectCodeSmells"),
                        FunctionTool.create(CodeReviewAgent.class, "analyzePerformancePatterns"),
                        FunctionTool.create(CodeReviewAgent.class, "scanDirectory"),
                        FunctionTool.create(CodeReviewAgent.class, "applyCodeFix"),
                        FunctionTool.create(CodeReviewAgent.class, "getFileContent"))
                .beforeModelCallbackSync(CodeReviewAgent::fixFileMimeTypesBeforeModel)
                .build();
    }

    // ============================================================================
    // TOOL IMPLEMENTATIONS
    // ============================================================================

    // Define a POJO for the response
    /**
     * Run security vulnerability scanning on code
     */
    @Schema(
            description =
                    "Run security vulnerability scanning using static analysis tools. "
                            + "Detects SQL injection, XSS, insecure deserialization, hard-coded secrets, etc.")
    public static SecurityScanResult runSecurityScan(
            @Schema(description = "Path to the file to scan") String filePath,
            @Schema(description = "Programming language (java, python, javascript, etc.)")
            String language,
            @Schema(description = "Invocation context for the function")
            String contextJson) {
        try {
            List<SecurityFinding> findings = new ArrayList<>();
            String content = Files.readString(Paths.get(filePath));

            // Language-specific security scanning
            if ("java".equalsIgnoreCase(language)) {
                findings.addAll(scanJavaSecurity(content, filePath));
            } else if ("python".equalsIgnoreCase(language)) {
                findings.addAll(scanPythonSecurity(content, filePath));
            } else if ("javascript".equalsIgnoreCase(language)
                    || "typescript".equalsIgnoreCase(language)) {
                findings.addAll(scanJavaScriptSecurity(content, filePath));
            }

            // Try to use external tools if available
            if ("java".equalsIgnoreCase(language)) {
                findings.addAll(runSpotBugs(filePath));
            } else if ("python".equalsIgnoreCase(language)) {
                findings.addAll(runBandit(filePath));
            }

            return new SecurityScanResult("success", findings.size(), findings);

        } catch (Exception e) {
            return new SecurityScanResult("error", 0, Collections.emptyList(), e.getMessage());
        }
    }

    /**
     * Analyze code complexity metrics
     */
    @Schema(
            description =
                    "Analyze code complexity including cyclomatic complexity, method length, and nesting depth")
    public static ComplexityResult analyzeCodeComplexity(
            @Schema(description = "Path to the file to analyze") String filePath,
            @Schema(description = "Programming language") String language,
            @Schema(description = "Invocation context for the function")
            String contextJson) {
        try {
            String content = Files.readString(Paths.get(filePath));
            List<ComplexityMetric> metrics = new ArrayList<>();

            if ("java".equalsIgnoreCase(language)) {
                metrics = analyzeJavaComplexity(content);
            } else if ("python".equalsIgnoreCase(language)) {
                metrics = analyzePythonComplexity(content);
            }

            int highComplexityCount = (int) metrics.stream().filter(m -> m.complexity > 10).count();

            return new ComplexityResult("success", highComplexityCount, metrics, null);

        } catch (Exception e) {
            return new ComplexityResult("error", 0, Collections.emptyList(), e.getMessage());
        }
    }

    /**
     * Check code style and formatting
     */
    @Schema(description = "Check code style violations, formatting issues, and naming conventions")
    public static StyleCheckResult checkCodeStyle(
            @Schema(description = "Path to the file") String filePath,
            @Schema(description = "Programming language") String language,
            @Schema(description = "Invocation context for the function")
            String contextJson) {
        try {
            List<StyleViolation> violations = new ArrayList<>();

            // Try external linters
            if ("java".equalsIgnoreCase(language)) {
                violations.addAll(runCheckstyle(filePath));
            } else if ("python".equalsIgnoreCase(language)) {
                violations.addAll(runFlake8(filePath));
            }

            return new StyleCheckResult("success", violations.size(), violations, null);

        } catch (Exception e) {
            return new StyleCheckResult("error", 0, Collections.emptyList(), e.getMessage());
        }
    }

    /**
     * Analyze test coverage
     */
    @Schema(description = "Analyze test coverage for the code file and identify untested code paths")
    public static TestCoverageResult analyzeTestCoverage(
            @Schema(description = "Path to the source file") String filePath,
            @Schema(description = "Programming language") String language,
            @Schema(description = "Invocation context for the function")
            String contextJson) {
        try {
            double coveragePercent = 0.0;
            List<Integer> missingLines = new ArrayList<>();

            if ("java".equalsIgnoreCase(language)) {
                // Run JaCoCo coverage
                CoverageResult coverage = runJaCoCo(filePath);
                coveragePercent = coverage.percentage;
                missingLines = coverage.missingLines;
            }

            return new TestCoverageResult("success", coveragePercent, missingLines, null);

        } catch (Exception e) {
            return new TestCoverageResult("error", 0.0, Collections.emptyList(), e.getMessage());
        }
    }

    /**
     * Check dependencies for vulnerabilities
     */
    @Schema(
            description =
                    "Check project dependencies for known security vulnerabilities using CVE databases")
    public static DependencyCheckResult checkDependencyVulnerabilities(
            @Schema(description = "Path to dependency file (pom.xml, requirements.txt, package.json)")
            String filePath,
            @Schema(description = "Invocation context for the function")
            String contextJson) {
        try {
            List<Vulnerability> vulnerabilities = new ArrayList<>();

            if (filePath.endsWith("pom.xml")) {
                vulnerabilities = runOWASPDependencyCheck(filePath);
            } else if (filePath.endsWith("requirements.txt")) {
                vulnerabilities = runPipAudit(filePath);
            } else if (filePath.endsWith("package.json")) {
                vulnerabilities = runNpmAudit(filePath);
            }

            long criticalCount =
                    vulnerabilities.stream().filter(v -> "CRITICAL".equals(v.severity)).count();

            return new DependencyCheckResult(
                    "success", vulnerabilities.size(), criticalCount, vulnerabilities, null);

        } catch (Exception e) {
            return new DependencyCheckResult(
                    "error", 0, 0, Collections.emptyList(), e.getMessage());
        }
    }

    /**
     * Detect code smells
     */
    @Schema(
            description =
                    "Detect common code smells and anti-patterns like long methods, magic numbers, god classes")
    public static CodeSmellResult detectCodeSmells(
            @Schema(description = "Path to the file") String filePath,
            @Schema(description = "Programming language") String language,
            @Schema(description = "Invocation context for the function")
            String contextJson) {
        try {
            String content = Files.readString(Paths.get(filePath));
            List<CodeSmell> smells = new ArrayList<>();

            // Pattern-based detection
            String[] lines = content.split("\n");

            // Detect long methods
            smells.addAll(detectLongMethods(lines, language));

            // Detect magic numbers
            smells.addAll(detectMagicNumbers(lines));

            // Detect TODO/FIXME comments
            smells.addAll(detectTodoComments(lines));

            // Detect debug statements
            smells.addAll(detectDebugStatements(lines, language));

            // Detect commented code
            smells.addAll(detectCommentedCode(lines, language));

            return new CodeSmellResult("success", smells.size(), smells, null);

        } catch (Exception e) {
            return new CodeSmellResult("error", 0, Collections.emptyList(), e.getMessage());
        }
    }

    /**
     * Analyze performance patterns
     */
    @Schema(
            description =
                    "Analyze code for performance issues like inefficient loops, N+1 queries, unnecessary allocations")
    public static PerformanceResult analyzePerformancePatterns(
            @Schema(description = "Path to the file") String filePath,
            @Schema(description = "Programming language") String language,
            @Schema(description = "Invocation context for the function")
            String contextJson) {
        try {
            String content = Files.readString(Paths.get(filePath));
            List<PerformanceIssue> issues = new ArrayList<>();
            String[] lines = content.split("\n");

            if ("java".equalsIgnoreCase(language)) {
                issues.addAll(analyzeJavaPerformance(lines));
            } else if ("python".equalsIgnoreCase(language)) {
                issues.addAll(analyzePythonPerformance(lines));
            }

            // Check for nested loops (O(n²) complexity)
            if (content.contains("for") && content.split("for").length > 2) {
                Pattern nestedLoop = Pattern.compile("for.*\\{[^}]*for", Pattern.DOTALL);
                if (nestedLoop.matcher(content).find()) {
                    issues.add(
                            new PerformanceIssue(
                                    0,
                                    "Nested loops detected - consider algorithmic optimization",
                                    "HIGH",
                                    "Review algorithm for better time complexity"));
                }
            }

            return new PerformanceResult("success", issues.size(), issues, null);

        } catch (Exception e) {
            return new PerformanceResult("error", 0, Collections.emptyList(), e.getMessage());
        }
    }

    /**
     * Perform comprehensive directory scanning
     */
    @Schema(description = "Scan a whole directory and analyze all source code and dependencies")
    public static DirectoryScanResult scanDirectory(
            @Schema(description = "Path to the directory to scan") String directoryPath,
            @Schema(description = "Invocation context for the function") String contextJson) {
        try {
            Path rootPath = Paths.get(directoryPath);
            if (!Files.exists(rootPath) || !Files.isDirectory(rootPath)) {
                return new DirectoryScanResult("error", 0, 0, 0, 0, 0,
                        Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                        Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                        "Directory does not exist or is not a directory: " + directoryPath);
            }

            List<String> scannedFiles = new ArrayList<>();
            List<SecurityFinding> securityFindings = new ArrayList<>();
            List<StyleViolation> styleViolations = new ArrayList<>();
            List<CodeSmell> codeSmells = new ArrayList<>();
            List<PerformanceIssue> performanceIssues = new ArrayList<>();
            List<Vulnerability> dependencyVulnerabilities = new ArrayList<>();

            // Find all files in the directory
            List<Path> allFiles;
            try (Stream<Path> walk = Files.walk(rootPath)) {
                allFiles = walk.filter(Files::isRegularFile).collect(Collectors.toList());
            }

            for (Path path : allFiles) {
                String pathStr = path.toString();
                String fileName = path.getFileName().toString();

                // Skip non-project/generated files and common large directories
                if (pathStr.contains("/.git/") || pathStr.contains("/.idea/") || pathStr.contains("/target/") ||
                    pathStr.contains("/node_modules/") || pathStr.contains("/venv/") || pathStr.contains("/.venv/")) {
                    continue;
                }

                // Check dependency files
                if ("pom.xml".equals(fileName) || "requirements.txt".equals(fileName) || "package.json".equals(fileName)) {
                    scannedFiles.add(pathStr);
                    try {
                        List<Vulnerability> vulns = new ArrayList<>();
                        if ("pom.xml".equals(fileName)) {
                            vulns = runOWASPDependencyCheck(pathStr);
                        } else if ("requirements.txt".equals(fileName)) {
                            vulns = runPipAudit(pathStr);
                        } else if ("package.json".equals(fileName)) {
                            vulns = runNpmAudit(pathStr);
                        }
                        dependencyVulnerabilities.addAll(vulns);
                    } catch (Exception e) {
                        // ignore/log
                    }
                    continue;
                }

                // Map extension to language
                String language = null;
                if (fileName.endsWith(".java")) {
                    language = "java";
                } else if (fileName.endsWith(".py")) {
                    language = "python";
                } else if (fileName.endsWith(".js") || fileName.endsWith(".jsx")) {
                    language = "javascript";
                } else if (fileName.endsWith(".ts") || fileName.endsWith(".tsx")) {
                    language = "typescript";
                }

                if (language != null) {
                    scannedFiles.add(pathStr);
                    try {
                        String content = Files.readString(path);
                        String[] lines = content.split("\n");

                        // 1. Security Scan
                        if ("java".equalsIgnoreCase(language)) {
                            securityFindings.addAll(scanJavaSecurity(content, pathStr));
                        } else if ("python".equalsIgnoreCase(language)) {
                            securityFindings.addAll(scanPythonSecurity(content, pathStr));
                            securityFindings.addAll(runBandit(pathStr));
                        } else if ("javascript".equalsIgnoreCase(language) || "typescript".equalsIgnoreCase(language)) {
                            securityFindings.addAll(scanJavaScriptSecurity(content, pathStr));
                        }

                        // 2. Style Violations
                        if ("java".equalsIgnoreCase(language)) {
                            styleViolations.addAll(runCheckstyle(pathStr));
                        } else if ("python".equalsIgnoreCase(language)) {
                            styleViolations.addAll(runFlake8(pathStr));
                        }

                        // 3. Code Smells
                        codeSmells.addAll(detectLongMethods(lines, language));
                        codeSmells.addAll(detectMagicNumbers(lines));
                        codeSmells.addAll(detectTodoComments(lines));
                        codeSmells.addAll(detectDebugStatements(lines, language));
                        codeSmells.addAll(detectCommentedCode(lines, language));

                        // 4. Performance Issues
                        if ("java".equalsIgnoreCase(language)) {
                            performanceIssues.addAll(analyzeJavaPerformance(lines));
                        } else if ("python".equalsIgnoreCase(language)) {
                            performanceIssues.addAll(analyzePythonPerformance(lines));
                        }

                        if (content.contains("for") && content.split("for").length > 2) {
                            Pattern nestedLoop = Pattern.compile("for.*\\{[^}]*for", Pattern.DOTALL);
                            if (nestedLoop.matcher(content).find()) {
                                performanceIssues.add(new PerformanceIssue(0,
                                        "Nested loops detected in " + fileName + " - consider algorithmic optimization",
                                        "HIGH", "Review algorithm for better time complexity"));
                            }
                        }
                    } catch (Exception e) {
                        // ignore/log file specific errors and continue
                    }
                }
            }

            return new DirectoryScanResult("success", scannedFiles.size(),
                    securityFindings.size(), styleViolations.size(),
                    codeSmells.size(), performanceIssues.size(),
                    scannedFiles, securityFindings, styleViolations,
                    codeSmells, performanceIssues, dependencyVulnerabilities,
                    "Directory scan completed successfully.");
        } catch (Exception e) {
            return new DirectoryScanResult("error", 0, 0, 0, 0, 0,
                    Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                    Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                    e.getMessage());
        }
    }

    /**
     * Apply a code fix to a specific file at a specific line.
     */
    @Schema(description = "Apply a code fix to a specific file at a specific line. ALWAYS ask the user for confirmation before calling this tool.")
    public static CodeFixResult applyCodeFix(
            @Schema(description = "Path to the file to modify") String filePath,
            @Schema(description = "Line number where the fix should be applied (1-indexed)") int line,
            @Schema(description = "The exact original content to replace") String originalContent,
            @Schema(description = "The new content to replace it with") String fixedContent,
            @Schema(description = "Invocation context for the function") String contextJson) {
        try {
            Path path = Paths.get(filePath);
            if (!Files.exists(path)) {
                return new CodeFixResult("error", filePath, line, "File not found: " + filePath);
            }

            List<String> fileLines = Files.readAllLines(path);
            if (line < 1 || line > fileLines.size()) {
                return new CodeFixResult("error", filePath, line, "Line number out of bounds: " + line + " (File has " + fileLines.size() + " lines)");
            }

            String currentLineContent = fileLines.get(line - 1);
            if (!currentLineContent.trim().contains(originalContent.trim())) {
                return new CodeFixResult("error", filePath, line,
                        "Safety check failed: Current content on line " + line + " ('" + currentLineContent.trim() +
                        "') does not contain expected original content ('" + originalContent.trim() + "')");
            }

            String newLineContent;
            if (currentLineContent.trim().equals(originalContent.trim())) {
                String indent = currentLineContent.substring(0, currentLineContent.indexOf(currentLineContent.trim()));
                newLineContent = indent + fixedContent.trim();
            } else {
                newLineContent = currentLineContent.replace(originalContent, fixedContent);
            }

            fileLines.set(line - 1, newLineContent);
            Files.write(path, fileLines);

            return new CodeFixResult("success", filePath, line, "Successfully applied fix: " + fixedContent.trim());
        } catch (Exception e) {
            return new CodeFixResult("error", filePath, line, "Error applying fix: " + e.getMessage());
        }
    }

    /**
     * Read the contents of a file.
     */
    @Schema(description = "Read the contents of a file. You can specify startLine and endLine to read a specific snippet (1-indexed).")
    public static FileContentResult getFileContent(
            @Schema(description = "Path to the file to read") String filePath,
            @Schema(description = "Start line number to read (optional, defaults to 1)") Integer startLine,
            @Schema(description = "End line number to read (optional, defaults to reading the whole file)") Integer endLine,
            @Schema(description = "Invocation context for the function") String contextJson) {
        try {
            Path path = Paths.get(filePath);
            if (!Files.exists(path)) {
                return new FileContentResult("error", null, "File not found: " + filePath);
            }

            List<String> fileLines = Files.readAllLines(path);
            int start = (startLine != null) ? startLine : 1;
            int end = (endLine != null) ? endLine : fileLines.size();

            if (start < 1) start = 1;
            if (end > fileLines.size()) end = fileLines.size();
            if (start > end) {
                return new FileContentResult("error", null, "Start line (" + start + ") cannot be greater than end line (" + end + ").");
            }

            StringBuilder sb = new StringBuilder();
            for (int i = start - 1; i < end; i++) {
                sb.append(i + 1).append(": ").append(fileLines.get(i)).append("\n");
            }

            return new FileContentResult("success", sb.toString(), "Successfully read lines " + start + " to " + end);
        } catch (Exception e) {
            return new FileContentResult("error", null, "Error reading file: " + e.getMessage());
        }
    }

    // ============================================================================
    // HELPER METHODS - SECURITY SCANNING
    // ============================================================================

    private static List<SecurityFinding> scanJavaSecurity(String content, String filePath) {
        List<SecurityFinding> findings = new ArrayList<>();
        String[] lines = content.split("\n");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int lineNum = i + 1;

            // SQL Injection
            if (line.contains("Statement") && line.contains("+")) {
                findings.add(
                        new SecurityFinding(
                                "SQL_INJECTION",
                                "HIGH",
                                lineNum,
                                "Possible SQL injection vulnerability - string concatenation in SQL query",
                                "Use PreparedStatement with parameterized queries"));
            }

            // Hard-coded passwords
            if (line.matches(".*password\\s*=\\s*[\"'].*[\"'].*")) {
                findings.add(
                        new SecurityFinding(
                                "HARDCODED_PASSWORD",
                                "CRITICAL",
                                lineNum,
                                "Hard-coded password detected",
                                "Store credentials in environment variables or secure vault"));
            }

            // Insecure Random
            if (line.contains("new Random()") || line.contains("Math.random()")) {
                findings.add(
                        new SecurityFinding(
                                "WEAK_RANDOM",
                                "MEDIUM",
                                lineNum,
                                "Using predictable random number generator",
                                "Use SecureRandom for security-sensitive operations"));
            }

            // Command Injection
            if (line.contains("Runtime.getRuntime().exec") && line.contains("+")) {
                findings.add(
                        new SecurityFinding(
                                "COMMAND_INJECTION",
                                "HIGH",
                                lineNum,
                                "Possible command injection vulnerability",
                                "Validate and sanitize all user inputs before execution"));
            }
        }

        return findings;
    }

    private static List<SecurityFinding> scanPythonSecurity(String content, String filePath) {
        List<SecurityFinding> findings = new ArrayList<>();
        String[] lines = content.split("\n");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int lineNum = i + 1;

            // SQL Injection
            if (line.contains("execute") && line.contains("%") || line.contains("+")) {
                findings.add(
                        new SecurityFinding(
                                "SQL_INJECTION",
                                "HIGH",
                                lineNum,
                                "Possible SQL injection - string formatting in query",
                                "Use parameterized queries with ?"));
            }

            // Pickle security
            if (line.contains("pickle.load")) {
                findings.add(
                        new SecurityFinding(
                                "INSECURE_DESERIALIZATION",
                                "HIGH",
                                lineNum,
                                "Pickle deserialization can execute arbitrary code",
                                "Use JSON for untrusted data"));
            }

            // eval() usage
            if (line.contains("eval(")) {
                findings.add(
                        new SecurityFinding(
                                "CODE_INJECTION",
                                "CRITICAL",
                                lineNum,
                                "eval() can execute arbitrary code",
                                "Avoid eval() or use ast.literal_eval() for safe evaluation"));
            }
        }

        return findings;
    }

    private static List<SecurityFinding> scanJavaScriptSecurity(String content, String filePath) {
        List<SecurityFinding> findings = new ArrayList<>();
        String[] lines = content.split("\n");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int lineNum = i + 1;

            // XSS vulnerability
            if (line.contains("innerHTML") && !line.contains("textContent")) {
                findings.add(
                        new SecurityFinding(
                                "XSS",
                                "HIGH",
                                lineNum,
                                "Potential XSS vulnerability using innerHTML",
                                "Use textContent or sanitize HTML input"));
            }

            // eval() usage
            if (line.contains("eval(")) {
                findings.add(
                        new SecurityFinding(
                                "CODE_INJECTION",
                                "HIGH",
                                lineNum,
                                "eval() executes arbitrary JavaScript",
                                "Avoid eval() or use JSON.parse() for safe parsing"));
            }
        }

        return findings;
    }

    private static List<SecurityFinding> runSpotBugs(String filePath) {
        // SpotBugs relies on bytecode analysis and does not currently support JDK 26 (major version 70).
        // Fallback is handled by regex-based scanJavaSecurity().
        return new ArrayList<>();
    }

    private static List<SecurityFinding> runBandit(String filePath) {
        List<SecurityFinding> findings = new ArrayList<>();
        try {
            String home = System.getProperty("user.home");
            String[] cmdOptions = {
                "bandit",
                home + "/Library/Python/3.9/bin/bandit",
                home + "/Library/Python/3.8/bin/bandit",
                home + "/Library/Python/3.10/bin/bandit",
                home + "/Library/Python/3.11/bin/bandit",
                home + "/Library/Python/3.12/bin/bandit"
            };

            String executable = "bandit";
            boolean found = false;
            for (String cmd : cmdOptions) {
                try {
                    Process p = new ProcessBuilder(cmd, "--version").start();
                    if (p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0) {
                        executable = cmd;
                        found = true;
                        break;
                    }
                } catch (Exception e) {}
            }

            List<String> command = new ArrayList<>();
            if (found) {
                command.add(executable);
            } else {
                command.addAll(Arrays.asList("python3", "-m", "bandit"));
            }
            command.addAll(Arrays.asList("-f", "json", filePath));

            String output = runCommandWithTimeout(command, null, 30, TimeUnit.SECONDS);
            if (!output.isEmpty()) {
                ObjectMapper mapper = new ObjectMapper();
                JsonNode root = mapper.readTree(output);

                JsonNode results = root.path("results");
                if (results.isArray()) {
                    for (JsonNode res : results) {
                        String testId = res.path("test_id").asText();
                        String severity = res.path("issue_severity").asText("MEDIUM").toUpperCase();
                        int line = res.path("line_number").asInt();
                        String desc = res.path("issue_text").asText();
                        String recommendation = "Review bandit rule " + testId + " to mitigate this vulnerability.";

                        findings.add(new SecurityFinding(testId, severity, line, desc, recommendation));
                    }
                }
            }
        } catch (Exception e) {
            // Bandit run failed
        }
        return findings;
    }

    // ============================================================================
    // HELPER METHODS - COMPLEXITY ANALYSIS
    // ============================================================================

    private static List<ComplexityMetric> analyzeJavaComplexity(String content) {
        List<ComplexityMetric> metrics = new ArrayList<>();
        Pattern methodPattern =
                Pattern.compile("(public|private|protected)?\\s+\\w+\\s+(\\w+)\\s*\\([^)]*\\)\\s*\\{");

        Matcher matcher = methodPattern.matcher(content);
        while (matcher.find()) {
            String methodName = matcher.group(2);
            int startPos = matcher.start();
            int complexity = calculateCyclomaticComplexity(content, startPos);

            metrics.add(new ComplexityMetric(methodName, complexity, getRank(complexity)));
        }

        return metrics;
    }

    private static List<ComplexityMetric> analyzePythonComplexity(String content) {
        List<ComplexityMetric> metrics = new ArrayList<>();
        Pattern methodPattern = Pattern.compile("def\\s+(\\w+)\\s*\\(");

        Matcher matcher = methodPattern.matcher(content);
        while (matcher.find()) {
            String methodName = matcher.group(1);
            int complexity = calculateCyclomaticComplexity(content, matcher.start());

            metrics.add(new ComplexityMetric(methodName, complexity, getRank(complexity)));
        }

        return metrics;
    }

    private static int calculateCyclomaticComplexity(String code, int startPos) {
        // Simplified complexity calculation
        String section = code.substring(startPos, Math.min(startPos + 1000, code.length()));
        int complexity = 1; // Base complexity

        // Count decision points
        complexity += countOccurrences(section, "if");
        complexity += countOccurrences(section, "else");
        complexity += countOccurrences(section, "for");
        complexity += countOccurrences(section, "while");
        complexity += countOccurrences(section, "case");
        complexity += countOccurrences(section, "catch");
        complexity += countOccurrences(section, "&&");
        complexity += countOccurrences(section, "||");

        return complexity;
    }

    private static String getRank(int complexity) {
        if (complexity <= 5) return "A";
        if (complexity <= 10) return "B";
        if (complexity <= 20) return "C";
        if (complexity <= 30) return "D";
        return "F";
    }

    // ============================================================================
    // HELPER METHODS - CODE SMELLS
    // ============================================================================

    private static List<CodeSmell> detectLongMethods(String[] lines, String language) {
        List<CodeSmell> smells = new ArrayList<>();
        int currentMethodStart = -1;
        int methodLines = 0;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();

            // Detect method start
            if (isMethodDeclaration(line, language)) {
                if (currentMethodStart != -1 && methodLines > 50) {
                    smells.add(
                            new CodeSmell(
                                    "long_method",
                                    currentMethodStart,
                                    "Method is " + methodLines + " lines long",
                                    "MEDIUM",
                                    "Break down into smaller, focused methods"));
                }
                currentMethodStart = i + 1;
                methodLines = 0;
            }

            if (currentMethodStart != -1) {
                methodLines++;
            }
        }

        return smells;
    }

    private static List<CodeSmell> detectMagicNumbers(String[] lines) {
        List<CodeSmell> smells = new ArrayList<>();
        Pattern magicNumberPattern = Pattern.compile("\\b\\d{2,}\\b");

        for (int i = 0; i < lines.length; i++) {
            Matcher matcher = magicNumberPattern.matcher(lines[i]);
            if (matcher.find()) {
                smells.add(
                        new CodeSmell(
                                "magic_number",
                                i + 1,
                                "Magic number detected: " + matcher.group(),
                                "LOW",
                                "Use named constants for better readability"));
            }
        }

        return smells;
    }

    private static List<CodeSmell> detectTodoComments(String[] lines) {
        List<CodeSmell> smells = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            if (lines[i].contains("TODO")
                    || lines[i].contains("FIXME")
                    || lines[i].contains("HACK")
                    || lines[i].contains("XXX")) {
                smells.add(
                        new CodeSmell(
                                "todo_comment",
                                i + 1,
                                "TODO/FIXME comment found",
                                "INFO",
                                "Address or create ticket for pending work"));
            }
        }

        return smells;
    }

    private static List<CodeSmell> detectDebugStatements(String[] lines, String language) {
        List<CodeSmell> smells = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            boolean isDebug = false;

            if ("java".equalsIgnoreCase(language) && line.contains("System.out.println")) {
                isDebug = true;
            } else if ("python".equalsIgnoreCase(language) && line.contains("print(")) {
                isDebug = true;
            } else if ("javascript".equalsIgnoreCase(language) && line.contains("console.log")) {
                isDebug = true;
            }

            if (isDebug) {
                smells.add(
                        new CodeSmell(
                                "debug_statement",
                                i + 1,
                                "Debug statement left in code",
                                "LOW",
                                "Remove or replace with proper logging"));
            }
        }

        return smells;
    }

    private static List<CodeSmell> detectCommentedCode(String[] lines, String language) {
        List<CodeSmell> smells = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("//") || line.startsWith("#")) {
                if (line.contains("{") || line.contains(";") || line.contains("=")) {
                    smells.add(
                            new CodeSmell(
                                    "commented_code",
                                    i + 1,
                                    "Commented-out code detected",
                                    "LOW",
                                    "Remove commented code or explain why it's kept"));
                }
            }
        }

        return smells;
    }

    // ============================================================================
    // HELPER METHODS - PERFORMANCE ANALYSIS
    // ============================================================================

    private static List<PerformanceIssue> analyzeJavaPerformance(String[] lines) {
        List<PerformanceIssue> issues = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];

            // String concatenation in loop
            if (line.contains("for")
                    && i + 1 < lines.length
                    && lines[i + 1].contains("+=")
                    && lines[i + 1].contains("\"")) {
                issues.add(
                        new PerformanceIssue(
                                i + 1,
                                "String concatenation in loop - inefficient",
                                "MEDIUM",
                                "Use StringBuilder for string building in loops"));
            }

            // Inefficient collection operations
            if (line.contains(".get(") && line.contains("for")) {
                issues.add(
                        new PerformanceIssue(
                                i + 1,
                                "Repeated get() calls in loop",
                                "LOW",
                                "Consider using iterator or enhanced for loop"));
            }
        }

        return issues;
    }

    private static List<PerformanceIssue> analyzePythonPerformance(String[] lines) {
        List<PerformanceIssue> issues = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];

            // range(len()) pattern
            if (line.contains("range(len(")) {
                issues.add(
                        new PerformanceIssue(
                                i + 1,
                                "Use enumerate() instead of range(len())",
                                "LOW",
                                "for i, item in enumerate(items): ..."));
            }
        }

        return issues;
    }

    // ============================================================================
    // HELPER METHODS - EXTERNAL TOOLS
    // ============================================================================

    private static List<StyleViolation> runCheckstyle(String filePath) {
        List<StyleViolation> violations = new ArrayList<>();
        Checker checker = new Checker();
        try {
            checker.setModuleClassLoader(Checker.class.getClassLoader());

            // Try to load google_checks.xml from classpath (bundled with checkstyle jar)
            java.net.URL configUrl = Checker.class.getResource("/google_checks.xml");
            if (configUrl == null) {
                configUrl = Checker.class.getResource("/sun_checks.xml");
            }
            if (configUrl == null) {
                return violations;
            }

            Configuration config = ConfigurationLoader.loadConfiguration(
                configUrl.toString(),
                new PropertiesExpander(System.getProperties())
            );

            checker.configure(config);

            checker.addListener(new AuditListener() {
                @Override
                public void auditStarted(AuditEvent event) {}
                @Override
                public void auditFinished(AuditEvent event) {}
                @Override
                public void fileStarted(AuditEvent event) {}
                @Override
                public void fileFinished(AuditEvent event) {}
                @Override
                public void addError(AuditEvent event) {
                    String msg = event.getMessage();
                    int line = event.getLine();
                    String severity = "MEDIUM";
                    if (event.getSeverityLevel() == SeverityLevel.ERROR) {
                        severity = "HIGH";
                    } else if (event.getSeverityLevel() == SeverityLevel.INFO) {
                        severity = "INFO";
                    }
                    String source = event.getSourceName();
                    if (source != null && source.contains(".")) {
                        source = source.substring(source.lastIndexOf('.') + 1);
                    }
                    violations.add(new StyleViolation(line, source, msg, severity));
                }
                @Override
                public void addException(AuditEvent event, Throwable throwable) {}
            });

            List<File> files = Collections.singletonList(new File(filePath));
            checker.process(files);
        } catch (Exception e) {
            // Checkstyle run failed
        } finally {
            checker.destroy();
        }
        return violations;
    }

    private static List<StyleViolation> runFlake8(String filePath) {
        List<StyleViolation> violations = new ArrayList<>();
        try {
            String home = System.getProperty("user.home");
            String[] cmdOptions = {
                "flake8",
                home + "/Library/Python/3.9/bin/flake8",
                home + "/Library/Python/3.8/bin/flake8",
                home + "/Library/Python/3.10/bin/flake8",
                home + "/Library/Python/3.11/bin/flake8",
                home + "/Library/Python/3.12/bin/flake8",
            };

            String executable = "flake8";
            boolean found = false;
            for (String cmd : cmdOptions) {
                try {
                    Process p = new ProcessBuilder(cmd, "--version").start();
                    if (p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0) {
                        executable = cmd;
                        found = true;
                        break;
                    }
                } catch (Exception e) {}
            }

            List<String> command = new ArrayList<>();
            if (found) {
                command.add(executable);
            } else {
                command.addAll(Arrays.asList("python3", "-m", "flake8"));
            }
            command.add("--format=%(row)d::%(code)s::%(text)s");
            command.add(filePath);

            String output = runCommandWithTimeout(command, null, 10, TimeUnit.SECONDS);
            if (!output.isEmpty()) {
                String[] lines = output.split("\n");
                for (String lineContent : lines) {
                    lineContent = lineContent.trim();
                    if (lineContent.isEmpty()) continue;
                    String[] parts = lineContent.split("::", 3);
                    if (parts.length >= 3) {
                        try {
                            int line = Integer.parseInt(parts[0]);
                            String code = parts[1];
                            String message = parts[2];
                            String severity = code.startsWith("E9") || code.startsWith("F") ? "HIGH" : "MEDIUM";
                            violations.add(new StyleViolation(line, code, message, severity));
                        } catch (NumberFormatException e) {
                            // Ignored
                        }
                    }
                }
            }
        } catch (Exception e) {
            // Flake8 run failed
        }
        return violations;
    }

    private static CoverageResult runJaCoCo(String filePath) {
        // Implementation would run JaCoCo
        return new CoverageResult(0.0, new ArrayList<>());
    }

    private static List<Vulnerability> runOWASPDependencyCheck(String filePath) {
        List<Vulnerability> vulnerabilities = new ArrayList<>();
        try {
            List<String> command = Arrays.asList("mvn", "org.owasp:dependency-check-maven:check", "-Dformat=JSON");
            runCommandWithTimeout(command, new File(filePath).getParentFile(), 2, TimeUnit.MINUTES);

            File reportFile = new File(new File(filePath).getParent(), "target/dependency-check-report.json");
            if (reportFile.exists()) {
                ObjectMapper mapper = new ObjectMapper();
                JsonNode root = mapper.readTree(reportFile);
                JsonNode dependencies = root.path("dependencies");
                if (dependencies.isArray()) {
                    for (JsonNode dep : dependencies) {
                        JsonNode vulns = dep.path("vulnerabilities");
                        if (vulns.isArray() && vulns.size() > 0) {
                            List<String> details = new ArrayList<>();
                            String highestSeverity = "LOW";
                            for (JsonNode vuln : vulns) {
                                String cve = vuln.path("name").asText();
                                String desc = vuln.path("description").asText();
                                String cvssSeverity = vuln.path("severity").asText("MEDIUM").toUpperCase();
                                if ("CRITICAL".equals(cvssSeverity)) {
                                    highestSeverity = "CRITICAL";
                                } else if ("HIGH".equals(cvssSeverity) && !"CRITICAL".equals(highestSeverity)) {
                                    highestSeverity = "HIGH";
                                } else if ("MEDIUM".equals(cvssSeverity) && !"CRITICAL".equals(highestSeverity) && !"HIGH".equals(highestSeverity)) {
                                    highestSeverity = "MEDIUM";
                                }
                                details.add(cve + ": " + desc);
                            }
                            vulnerabilities.add(new Vulnerability(details, highestSeverity));
                        }
                    }
                }
            }
        } catch (Exception e) {
            // OWASP Dependency Check run failed
        }
        return vulnerabilities;
    }

    private static List<Vulnerability> runPipAudit(String filePath) {
        List<Vulnerability> vulnerabilities = new ArrayList<>();
        try {
            String home = System.getProperty("user.home");
            String[] cmdOptions = {
                "pip-audit",
                home + "/Library/Python/3.9/bin/pip-audit",
                home + "/Library/Python/3.8/bin/pip-audit",
                home + "/Library/Python/3.10/bin/pip-audit",
                home + "/Library/Python/3.11/bin/pip-audit",
                home + "/Library/Python/3.12/bin/pip-audit"
            };

            String executable = "pip-audit";
            boolean found = false;
            for (String cmd : cmdOptions) {
                try {
                    Process p = new ProcessBuilder(cmd, "--version").start();
                    if (p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0) {
                        executable = cmd;
                        found = true;
                        break;
                    }
                } catch (Exception e) {}
            }

            List<String> command = new ArrayList<>();
            if (found) {
                command.add(executable);
            } else {
                command.addAll(Arrays.asList("python3", "-m", "pip_audit"));
            }
            command.addAll(Arrays.asList("-r", filePath, "-f", "json"));

            String output = runCommandWithTimeout(command, null, 30, TimeUnit.SECONDS);
            if (!output.isEmpty()) {
                ObjectMapper mapper = new ObjectMapper();
                JsonNode root = mapper.readTree(output);
                JsonNode dependencies = root.path("dependencies");
                if (dependencies.isArray()) {
                    for (JsonNode dep : dependencies) {
                        JsonNode vulns = dep.path("vulns");
                        if (vulns.isArray() && vulns.size() > 0) {
                            List<String> details = new ArrayList<>();
                            for (JsonNode vuln : vulns) {
                                String id = vuln.path("id").asText();
                                String desc = vuln.path("description").asText();
                                details.add(id + " (in " + dep.path("name").asText() + "): " + desc);
                            }
                            vulnerabilities.add(new Vulnerability(details, "HIGH"));
                        }
                    }
                }
            }
        } catch (Exception e) {
            // pip-audit run failed
        }
        return vulnerabilities;
    }

    private static List<Vulnerability> runNpmAudit(String filePath) {
        List<Vulnerability> vulnerabilities = new ArrayList<>();
        try {
            File file = new File(filePath);
            List<String> command = Arrays.asList("npm", "audit", "--json");
            String output = runCommandWithTimeout(command, file.getParentFile(), 30, TimeUnit.SECONDS);
            if (!output.isEmpty()) {
                ObjectMapper mapper = new ObjectMapper();
                JsonNode root = mapper.readTree(output);
                JsonNode vulns = root.path("vulnerabilities");
                if (vulns.isObject()) {
                    Iterator<Map.Entry<String, JsonNode>> fields = vulns.fields();
                    while (fields.hasNext()) {
                        Map.Entry<String, JsonNode> field = fields.next();
                        String pkgName = field.getKey();
                        JsonNode pkgNode = field.getValue();
                        String severity = pkgNode.path("severity").asText("HIGH").toUpperCase();

                        List<String> details = new ArrayList<>();
                        JsonNode via = pkgNode.path("via");
                        if (via.isArray()) {
                            for (JsonNode advisory : via) {
                                if (advisory.isObject()) {
                                    String title = advisory.path("title").asText();
                                    String url = advisory.path("url").asText();
                                    details.add(pkgName + ": " + title + " (" + url + ")");
                                }
                            }
                        }
                        if (details.isEmpty()) {
                            details.add("Vulnerable dependency in package: " + pkgName);
                        }
                        vulnerabilities.add(new Vulnerability(details, severity));
                    }
                }
            }
        } catch (Exception e) {
            // npm audit run failed
        }
        return vulnerabilities;
    }

    // ============================================================================
    // UTILITY METHODS
    // ============================================================================

    private static int countOccurrences(String text, String pattern) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(pattern, index)) != -1) {
            count++;
            index += pattern.length();
        }
        return count;
    }

    private static String runCommandWithTimeout(List<String> command, File workingDir, long timeout, TimeUnit unit) {
        try {
            ProcessBuilder pb = new ProcessBuilder(command);
            if (workingDir != null) {
                pb.directory(workingDir);
            }
            pb.redirectErrorStream(true);
            Process process = pb.start();

            StringBuilder output = new StringBuilder();
            try (Scanner scanner = new Scanner(process.getInputStream(), "UTF-8")) {
                while (scanner.hasNextLine()) {
                    output.append(scanner.nextLine()).append("\n");
                }
            }

            boolean finished = process.waitFor(timeout, unit);
            if (!finished) {
                process.destroyForcibly();
                return "";
            }
            return output.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static boolean isMethodDeclaration(String line, String language) {
        if ("java".equalsIgnoreCase(language)) {
            return line.matches(".*(public|private|protected).*\\(.*\\).*\\{.*");
        } else if ("python".equalsIgnoreCase(language)) {
            return line.trim().startsWith("def ");
        }
        return false;
    }

}
