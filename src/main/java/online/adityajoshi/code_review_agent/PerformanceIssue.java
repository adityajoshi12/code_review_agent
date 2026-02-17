package online.adityajoshi.code_review_agent;

public class PerformanceIssue {
    public int line;
    public String issue;
    public String severity;
    public String suggestion;

    public PerformanceIssue() {}

    public PerformanceIssue(int line, String issue, String severity, String suggestion) {
        this.line = line;
        this.issue = issue;
        this.severity = severity;
        this.suggestion = suggestion;
    }
}
