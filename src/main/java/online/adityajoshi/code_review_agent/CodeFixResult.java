package online.adityajoshi.code_review_agent;

public class CodeFixResult {
    public String status;
    public String filePath;
    public int line;
    public String message;

    public CodeFixResult() {}

    public CodeFixResult(String status, String filePath, int line, String message) {
        this.status = status;
        this.filePath = filePath;
        this.line = line;
        this.message = message;
    }
}
