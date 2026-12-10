package bd.edu.diu.stockpilot.api.dto;

import jakarta.validation.constraints.*;
import bd.edu.diu.stockpilot.domain.enums.*;

public final class StatusChangeRequest {
    @NotNull
    private AccountStatus status;
    @NotBlank @Size(max=254)
    private String reason;
    public StatusChangeRequest() { }
    public AccountStatus getStatus() { return status; }
    public void setStatus(AccountStatus status) { this.status=status; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason=reason; }
}

