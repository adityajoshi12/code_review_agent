package online.adityajoshi.code_review_agent;

public class FileContentResult {
    public String status;
    public String content;
    public String message;

    public FileContentResult() {}

    public FileContentResult(String status, String content, String message) {
        this.status = status;
        this.content = content;
        this.message = message;
    }
}
