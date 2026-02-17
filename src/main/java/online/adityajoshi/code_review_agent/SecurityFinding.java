package online.adityajoshi.code_review_agent;

public class SecurityFinding {
    public String type;
    public String severity;
    public int line;
    public String description;
    public String recommendation;

    public SecurityFinding() {}

    public SecurityFinding(
            String type, String severity, int line, String description, String recommendation) {
        this.type = type;
        this.severity = severity;
        this.line = line;
        this.description = description;
        this.recommendation = recommendation;
    }
}
