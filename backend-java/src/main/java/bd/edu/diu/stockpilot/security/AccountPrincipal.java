package bd.edu.diu.stockpilot.security;

import bd.edu.diu.stockpilot.application.account.StoredAccount;
import bd.edu.diu.stockpilot.domain.enums.AccountStatus;
import org.springframework.security.core.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import java.util.*;

public final class AccountPrincipal implements UserDetails, CredentialsContainer {
    private final String userId;
    private final String email;
    private final String role;
    private final boolean enabled;
    private final long authenticationVersion;
    private transient String passwordHash;

    public AccountPrincipal(StoredAccount account) {
        userId=account.getUser().getId(); email=account.getUser().getEmail(); role=account.getUser().getRole().name();
        enabled=account.getUser().getStatus()==AccountStatus.ACTIVE;
        authenticationVersion=account.getAuthenticationVersion(); passwordHash=account.getPasswordHash();
    }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return List.of(new SimpleGrantedAuthority("ROLE_"+role)); }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return email; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public void eraseCredentials() { passwordHash=null; }
    public String getUserId() { return userId; }
    public String getRole() { return role; }
    public long getAuthenticationVersion() { return authenticationVersion; }
}

