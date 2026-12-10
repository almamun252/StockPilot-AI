package bd.edu.diu.stockpilot.api.dto;

import jakarta.validation.constraints.*;
import bd.edu.diu.stockpilot.domain.enums.*;

public final class LoginRequest {
    @NotBlank @Size(max=254)
    private String email;
    @NotBlank @Size(max=128)
    private String password;
    public LoginRequest() { }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email=email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password=password; }
}

