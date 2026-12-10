package bd.edu.diu.stockpilot.domain.exception;

// Abstraction: domain failures share a safe, meaningful exception family.
public abstract class StockPilotException extends RuntimeException {
    protected StockPilotException(String message) { super(message); }
    protected StockPilotException(String message, Throwable cause) { super(message, cause); }
}

