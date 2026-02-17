package online.adityajoshi.code_review_agent;

import java.util.List;

public class ComplexityResult {
    public String status;
    public int highComplexityCount;
    public List<ComplexityMetric> metrics;
    public String message;

    public ComplexityResult() {}

    public ComplexityResult(
            String status, int highComplexityCount, List<ComplexityMetric> metrics, String message) {
        this.status = status;
        this.highComplexityCount = highComplexityCount;
        this.metrics = metrics;
        this.message = message;
    }
}
