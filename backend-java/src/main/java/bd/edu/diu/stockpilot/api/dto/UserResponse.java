package bd.edu.diu.stockpilot.api.dto;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.*;

// Explicit allowlist: credentials, hashes, session IDs and security revisions are absent.
public final class UserResponse {
    private final String id;
    private final String email;
    private final String displayName;
    private final Role role;
    private final AccountStatus status;
    private final String phone;
    private final String address;
    public UserResponse(User user) {
        id=user.getId(); email=user.getEmail(); displayName=user.getDisplayName(); role=user.getRole(); status=user.getStatus();
        if (user instanceof Customer customer) { phone=customer.getPhone(); address=customer.getAddress(); }
        else { phone=null; address=null; }
    }
    public String getId() { return id; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public Role getRole() { return role; }
    public AccountStatus getStatus() { return status; }
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
}

