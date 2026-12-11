package bd.edu.diu.stockpilot.advisor;
/** Safe classified failure; never retains a response body, URL key or raw exception. */
public final class ProviderFailure extends RuntimeException {
    private final String status;
    public ProviderFailure(String status) { super(status); this.status=status; }
    public String getStatus() { return status; }
}
