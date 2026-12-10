package bd.edu.diu.stockpilot.security;

import bd.edu.diu.stockpilot.application.account.StoredAccount;
import bd.edu.diu.stockpilot.domain.enums.AccountStatus;
import bd.edu.diu.stockpilot.repository.UserRepository;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Optional;

public final class ActiveAccountFilter extends OncePerRequestFilter {
    private final UserRepository repository;
    private final SessionEnder sessions;
    private final ErrorResponder errors;
    public ActiveAccountFilter(UserRepository repository,SessionEnder sessions,ErrorResponder errors) {
        this.repository=repository; this.sessions=sessions; this.errors=errors;
    }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        Authentication authentication=SecurityContextHolder.getContext().getAuthentication();
        if (authentication!=null && authentication.getPrincipal() instanceof AccountPrincipal principal) {
            Optional<StoredAccount> current;
            try {
                current=repository.findById(principal.getUserId());
            } catch (org.springframework.dao.DataAccessException error) {
                // Fail closed when current account permissions cannot be verified.
                errors.write(request,response,503,"SERVICE_UNAVAILABLE","Account verification is temporarily unavailable");
                return;
            }
            if (current.isEmpty() || current.get().getUser().getStatus()!=AccountStatus.ACTIVE
                    || current.get().getAuthenticationVersion()!=principal.getAuthenticationVersion()
                    || !current.get().getUser().getRole().name().equals(principal.getRole())) {
                sessions.end(request,response,authentication);
                errors.write(request,response,401,"AUTHENTICATION_REQUIRED","Authentication required");
                return;
            }
        }
        chain.doFilter(request,response);
    }
}

