package bd.edu.diu.stockpilot.infrastructure.ai;
public final class CredentialStorageException extends RuntimeException {
    public CredentialStorageException() { super("Credential storage is unavailable. Restore the original encryption master key or contact the administrator."); }
}
