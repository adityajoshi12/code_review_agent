package online.adityajoshi.code_review_agent;

import java.util.List;

public class DependencyCheckResult {
    public String status;
    public int totalVulnerabilities;
    public long criticalCount;
    public List<Vulnerability> vulnerabilities;
    public String message;

    public DependencyCheckResult() {}

    public DependencyCheckResult(
            String status,
            int totalVulnerabilities,
            long criticalCount,
            List<Vulnerability> vulnerabilities,
            String message) {
        this.status = status;
        this.totalVulnerabilities = totalVulnerabilities;
        this.criticalCount = criticalCount;
        this.vulnerabilities = vulnerabilities;
        this.message = message;
    }
}
