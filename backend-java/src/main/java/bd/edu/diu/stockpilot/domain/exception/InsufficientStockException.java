package bd.edu.diu.stockpilot.domain.exception;

// Inheritance: callers distinguish this business failure from invalid input.
public final class InsufficientStockException extends StockPilotException {
    public InsufficientStockException(String message) { super(message); }
}

