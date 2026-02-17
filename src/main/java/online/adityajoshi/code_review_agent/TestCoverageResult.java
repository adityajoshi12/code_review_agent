package online.adityajoshi.code_review_agent;

import java.util.List;

public class TestCoverageResult {
    public String status;
    public double coveragePercent;
    public List<Integer> missingLines;
    public String message;

    public TestCoverageResult() {}

    public TestCoverageResult(
            String status, double coveragePercent, List<Integer> missingLines, String message) {
        this.status = status;
        this.coveragePercent = coveragePercent;
        this.missingLines = missingLines;
        this.message = message;
    }
}
