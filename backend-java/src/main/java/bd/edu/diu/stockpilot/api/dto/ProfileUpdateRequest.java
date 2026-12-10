package bd.edu.diu.stockpilot.api.dto;

import jakarta.validation.constraints.*;
import bd.edu.diu.stockpilot.domain.enums.*;

public final class ProfileUpdateRequest {
    @Size(min=1,max=120)
    private String displayName;
    @Size(min=1,max=254)
    private String phone;
    @Size(min=1,max=254)
    private String address;
    public ProfileUpdateRequest() { }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName=displayName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone=phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address=address; }
}

