package bd.edu.diu.stockpilot.application.account;

import bd.edu.diu.stockpilot.domain.exception.StockPilotException;

public final class AccountException extends StockPilotException {
    public enum Kind { INVALID, UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, CONFLICT, PRECONDITION, RATE_LIMITED }
    private final Kind kind;
    public AccountException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }
    public Kind getKind() { return kind; }
}

