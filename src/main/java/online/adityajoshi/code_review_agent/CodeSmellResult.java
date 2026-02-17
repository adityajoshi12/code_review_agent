package online.adityajoshi.code_review_agent;

import java.util.List;

public class CodeSmellResult {
    public String status;
    public int totalSmells;
    public List<CodeSmell> codeSmells;
    public String message;

    public CodeSmellResult() {}

    public CodeSmellResult(String status, int totalSmells, List<CodeSmell> codeSmells, String message) {
        this.status = status;
        this.totalSmells = totalSmells;
        this.codeSmells = codeSmells;
        this.message = message;
    }
}
