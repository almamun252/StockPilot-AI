package bd.edu.diu.stockpilot.security;

import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.repository.UserRepository;
import org.springframework.security.core.userdetails.*;

public final class JdbcAccountDetailsService implements UserDetailsService {
    private final UserRepository repository;
    public JdbcAccountDetailsService(UserRepository repository) { this.repository=repository; }
    @Override public UserDetails loadUserByUsername(String email) {
        return repository.findByEmail(AccountService.normalizeEmail(email)).map(AccountPrincipal::new)
                .orElseThrow(() -> new UsernameNotFoundException("Authentication failed"));
    }
}

