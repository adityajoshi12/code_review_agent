package online.adityajoshi.code_review_agent;

public class CodeSmell {
    public String type;
    public int line;
    public String description;
    public String severity;
    public String suggestion;

    public CodeSmell() {}

    public CodeSmell(String type, int line, String description, String severity, String suggestion) {
        this.type = type;
        this.line = line;
        this.description = description;
        this.severity = severity;
        this.suggestion = suggestion;
    }
}
