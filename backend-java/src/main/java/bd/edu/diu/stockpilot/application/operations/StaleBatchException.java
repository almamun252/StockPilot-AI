package bd.edu.diu.stockpilot.application.operations;
public final class StaleBatchException extends RuntimeException {
    public StaleBatchException() { super("Batch version has changed"); }
}
