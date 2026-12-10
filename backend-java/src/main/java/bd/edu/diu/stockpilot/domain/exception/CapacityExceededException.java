package bd.edu.diu.stockpilot.domain.exception;

// Inheritance: callers distinguish this business failure from invalid input.
public final class CapacityExceededException extends StockPilotException {
    public CapacityExceededException(String message) { super(message); }
}

