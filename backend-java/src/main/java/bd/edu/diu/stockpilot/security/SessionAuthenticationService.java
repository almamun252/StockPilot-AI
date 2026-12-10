package bd.edu.diu.stockpilot.security;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.domain.user.User;
import jakarta.servlet.http.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.*;
import org.springframework.security.core.context.*;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;

public final class SessionAuthenticationService {
    private final AuthenticationManager manager;
    private final SessionAuthenticationStrategy strategy;
    private final SecurityContextRepository contexts;
    private final AccountService accounts;
    private final int idleSeconds;
    public SessionAuthenticationService(AuthenticationManager manager,SessionAuthenticationStrategy strategy,
                                        SecurityContextRepository contexts,AccountService accounts,int idleSeconds) {
        this.manager=manager; this.strategy=strategy; this.contexts=contexts; this.accounts=accounts;
        if (idleSeconds<1 || idleSeconds>86400) { throw new IllegalArgumentException("Session timeout must be between one second and one day"); }
        this.idleSeconds=idleSeconds;
    }
    public User login(String email,String password,HttpServletRequest request,HttpServletResponse response) {
        try {
            Authentication authentication=manager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email,password));
            AccountPrincipal principal=(AccountPrincipal)authentication.getPrincipal();
            User user=accounts.recordLogin(principal.getUserId(),principal.getAuthenticationVersion());
            // Explicitly rotate the ID and clear the old CSRF token for custom JSON login.
            strategy.onAuthentication(authentication,request,response);
            request.getSession(true).setMaxInactiveInterval(idleSeconds);
            SecurityContext context=SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            contexts.saveContext(context,request,response);
            return user;
        } catch (AuthenticationException failure) {
            throw new AccountException(AccountException.Kind.UNAUTHENTICATED,"Authentication failed");
        }
    }
}

