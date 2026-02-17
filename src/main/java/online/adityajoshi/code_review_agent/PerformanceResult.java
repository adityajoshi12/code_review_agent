package online.adityajoshi.code_review_agent;

import java.util.List;

public class PerformanceResult {
    public String status;
    public int totalIssues;
    public List<PerformanceIssue> performanceIssues;
    public String message;

    public PerformanceResult() {}

    public PerformanceResult(
            String status, int totalIssues, List<PerformanceIssue> performanceIssues, String message) {
        this.status = status;
        this.totalIssues = totalIssues;
        this.performanceIssues = performanceIssues;
        this.message = message;
    }
}
