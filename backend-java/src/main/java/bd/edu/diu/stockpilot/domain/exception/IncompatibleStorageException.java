package bd.edu.diu.stockpilot.domain.exception;

// Inheritance: callers distinguish this business failure from invalid input.
public final class IncompatibleStorageException extends StockPilotException {
    public IncompatibleStorageException(String message) { super(message); }
}

