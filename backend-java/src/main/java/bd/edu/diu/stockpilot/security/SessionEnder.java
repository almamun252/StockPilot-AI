package bd.edu.diu.stockpilot.security;

import jakarta.servlet.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.*;
import org.springframework.security.web.csrf.*;

public final class SessionEnder {
    private final LogoutHandler logout;
    public SessionEnder(CsrfTokenRepository csrf) {
        logout=new CompositeLogoutHandler(new CsrfLogoutHandler(csrf),new SecurityContextLogoutHandler(),
                new CookieClearingLogoutHandler("STOCKPILOT_SESSION"));
    }
    public void end(HttpServletRequest request,HttpServletResponse response,Authentication authentication) {
        logout.logout(request,response,authentication);
    }
}

