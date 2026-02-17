package online.adityajoshi.code_review_agent;

import java.util.List;

public class SecurityScanResult {
    public String status;
    public int totalIssues;
    public List<SecurityFinding> findings;
    public String message;

    public SecurityScanResult() {}

    public SecurityScanResult(String status, int totalIssues, List<SecurityFinding> findings) {
        this(status, totalIssues, findings, null);
    }

    public SecurityScanResult(
            String status, int totalIssues, List<SecurityFinding> findings, String message) {
        this.status = status;
        this.totalIssues = totalIssues;
        this.findings = findings;
        this.message = message;
    }
}
