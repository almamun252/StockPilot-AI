package bd.edu.diu.stockpilot.application.account;

public final class MutationReceipt {
    private final String requestHash;
    private final String resultId;
    public MutationReceipt(String requestHash, String resultId) { this.requestHash = requestHash; this.resultId = resultId; }
    public String getRequestHash() { return requestHash; }
    public String getResultId() { return resultId; }
}

