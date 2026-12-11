package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.api.dto.*;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.account.PasswordPolicy;
import bd.edu.diu.stockpilot.domain.user.User;
import bd.edu.diu.stockpilot.security.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
public class AuthController {
    private final AccountService accounts;
    private final PasswordPolicy passwordPolicy;
    private final SessionAuthenticationService authentication;
    private final SessionEnder sessions;
    private final AuthThrottle throttle;
    private final int loginLimit;
    private final int registrationLimit;
    private final int csrfLimit;
    public AuthController(AccountService accounts,SessionAuthenticationService authentication,SessionEnder sessions,
                          AuthThrottle throttle,Environment environment,PasswordPolicy passwordPolicy) {
        this.passwordPolicy=passwordPolicy;
        this.accounts=accounts; this.authentication=authentication; this.sessions=sessions; this.throttle=throttle;
        loginLimit=environment.getProperty("stockpilot.security.login-limit",Integer.class,20);
        registrationLimit=environment.getProperty("stockpilot.security.registration-limit",Integer.class,5);
        csrfLimit=environment.getProperty("stockpilot.security.csrf-limit",Integer.class,120);
        if (loginLimit<1 || registrationLimit<1 || csrfLimit<1) { throw new IllegalStateException("Authentication limits must be positive"); }
    }
    @GetMapping("/password-policy")
    public Map<String,Integer> passwordPolicy() { return passwordPolicy.publicView(); }
    @GetMapping("/csrf")
    public Map<String,String> csrf(CsrfToken token,HttpServletRequest request) {
        throttle.consume("csrf:"+request.getRemoteAddr(),csrfLimit,Duration.ofMinutes(1));
        return Map.of("token",token.getToken(),"headerName",token.getHeaderName());
    }
    @PostMapping(value="/register",consumes="application/json")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegistrationRequest body,HttpServletRequest request) {
        throttle.consume("register:"+request.getRemoteAddr(),registrationLimit,Duration.ofHours(1));
        User user=accounts.register(body.getEmail(),body.getPassword(),body.getDisplayName(),body.getRole(),body.getPhone(),body.getAddress());
        return ResponseEntity.created(URI.create("/api/v1/me")).body(new UserResponse(user));
    }
    @PostMapping(value="/login",consumes="application/json")
    public UserResponse login(@Valid @RequestBody LoginRequest body,HttpServletRequest request,HttpServletResponse response) {
        throttle.consume("login:"+request.getRemoteAddr(),loginLimit,Duration.ofMinutes(1));
        return new UserResponse(authentication.login(body.getEmail(),body.getPassword(),request,response));
    }
    @GetMapping("/me")
    public UserResponse current(@AuthenticationPrincipal AccountPrincipal principal) { return new UserResponse(accounts.ownProfile(principal.getUserId())); }
    @PostMapping(value="/password",consumes="application/json")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AccountPrincipal principal,
                                              @Valid @RequestBody PasswordChangeRequest body,Authentication current,
                                              HttpServletRequest request,HttpServletResponse response) {
        throttle.consume("password:"+principal.getUserId(),10,Duration.ofMinutes(1));
        accounts.changePassword(principal.getUserId(),body.getCurrentPassword(),body.getNewPassword());
        sessions.end(request,response,current);
        return ResponseEntity.noContent().build();
    }
}

