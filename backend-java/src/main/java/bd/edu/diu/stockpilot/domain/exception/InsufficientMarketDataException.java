package bd.edu.diu.stockpilot.domain.exception;

// Inheritance: callers distinguish this business failure from invalid input.
public final class InsufficientMarketDataException extends StockPilotException {
    public InsufficientMarketDataException(String message) { super(message); }
}

