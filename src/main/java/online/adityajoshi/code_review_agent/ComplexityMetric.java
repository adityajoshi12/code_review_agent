package online.adityajoshi.code_review_agent;

public class ComplexityMetric {
    public String function;
    public int complexity;
    public String rank;

    public ComplexityMetric() {}

    public ComplexityMetric(String function, int complexity, String rank) {
        this.function = function;
        this.complexity = complexity;
        this.rank = rank;
    }
}
