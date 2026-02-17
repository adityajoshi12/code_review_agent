package online.adityajoshi.code_review_agent;

public class StyleViolation {
    public int line;
    public String code;
    public String message;
    public String severity;

    public StyleViolation() {}

    public StyleViolation(int line, String code, String message, String severity) {
        this.line = line;
        this.code = code;
        this.message = message;
        this.severity = severity;
    }
}
