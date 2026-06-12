package online.adityajoshi.code_review_agent;

import java.util.List;

public class DirectoryScanResult {
    public String status;
    public int totalFilesScanned;
    public int totalSecurityIssues;
    public int totalStyleIssues;
    public int totalCodeSmells;
    public int totalPerformanceIssues;
    public List<String> scannedFiles;
    public List<SecurityFinding> securityFindings;
    public List<StyleViolation> styleViolations;
    public List<CodeSmell> codeSmells;
    public List<PerformanceIssue> performanceIssues;
    public List<Vulnerability> dependencyVulnerabilities;
    public String message;

    public DirectoryScanResult() {}

    public DirectoryScanResult(String status, int totalFilesScanned,
                               int totalSecurityIssues, int totalStyleIssues,
                               int totalCodeSmells, int totalPerformanceIssues,
                               List<String> scannedFiles,
                               List<SecurityFinding> securityFindings,
                               List<StyleViolation> styleViolations,
                               List<CodeSmell> codeSmells,
                               List<PerformanceIssue> performanceIssues,
                               List<Vulnerability> dependencyVulnerabilities,
                               String message) {
        this.status = status;
        this.totalFilesScanned = totalFilesScanned;
        this.totalSecurityIssues = totalSecurityIssues;
        this.totalStyleIssues = totalStyleIssues;
        this.totalCodeSmells = totalCodeSmells;
        this.totalPerformanceIssues = totalPerformanceIssues;
        this.scannedFiles = scannedFiles;
        this.securityFindings = securityFindings;
        this.styleViolations = styleViolations;
        this.codeSmells = codeSmells;
        this.performanceIssues = performanceIssues;
        this.dependencyVulnerabilities = dependencyVulnerabilities;
        this.message = message;
    }
}
