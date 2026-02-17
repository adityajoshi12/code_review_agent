package online.adityajoshi.code_review_agent;

import java.util.ArrayList;
import java.util.List;

public class CoverageResult {
    public double percentage;
    public List<Integer> missingLines;

    public CoverageResult() {
        this.missingLines = new ArrayList<>();
    }

    public CoverageResult(double percentage, ArrayList<Integer> missingLines) {
        this.percentage = percentage;
        this.missingLines = missingLines;
    }
}
