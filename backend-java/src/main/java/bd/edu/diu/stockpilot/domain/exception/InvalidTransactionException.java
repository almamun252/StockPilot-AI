package bd.edu.diu.stockpilot.domain.exception;

// Inheritance: callers distinguish this business failure from invalid input.
public final class InvalidTransactionException extends StockPilotException {
    public InvalidTransactionException(String message) { super(message); }
}

