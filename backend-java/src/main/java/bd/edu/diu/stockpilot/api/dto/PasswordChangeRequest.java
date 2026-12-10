package bd.edu.diu.stockpilot.api.dto;

import jakarta.validation.constraints.*;
import bd.edu.diu.stockpilot.domain.enums.*;

public final class PasswordChangeRequest {
    @NotBlank @Size(max=128)
    private String currentPassword;
    @NotBlank @Size(min=12,max=128)
    private String newPassword;
    public PasswordChangeRequest() { }
    public String getCurrentPassword() { return currentPassword; }
    public void setCurrentPassword(String currentPassword) { this.currentPassword=currentPassword; }
    public String getNewPassword() { return newPassword; }
    public void setNewPassword(String newPassword) { this.newPassword=newPassword; }
}

