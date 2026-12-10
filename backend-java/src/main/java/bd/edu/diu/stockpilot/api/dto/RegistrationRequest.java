package bd.edu.diu.stockpilot.api.dto;

import jakarta.validation.constraints.*;
import bd.edu.diu.stockpilot.domain.enums.*;

public final class RegistrationRequest {
    @NotBlank @Email @Size(max=254)
    private String email;
    @NotBlank @Size(min=12,max=128)
    private String password;
    @NotBlank @Size(max=120)
    private String displayName;
    @NotNull
    private Role role;
    @NotBlank @Size(max=254)
    private String phone;
    @NotBlank @Size(max=254)
    private String address;
    public RegistrationRequest() { }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email=email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password=password; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName=displayName; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role=role; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone=phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address=address; }
}

