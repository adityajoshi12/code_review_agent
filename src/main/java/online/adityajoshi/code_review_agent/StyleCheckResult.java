package online.adityajoshi.code_review_agent;

import java.util.List;

public class StyleCheckResult {
    public String status;
    public int totalViolations;
    public List<StyleViolation> violations;
    public String message;

    public StyleCheckResult() {}

    public StyleCheckResult(
            String status, int totalViolations, List<StyleViolation> violations, String message) {
        this.status = status;
        this.totalViolations = totalViolations;
        this.violations = violations;
        this.message = message;
    }
}
