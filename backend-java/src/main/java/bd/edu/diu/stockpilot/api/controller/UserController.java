package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.api.dto.*;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.User;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/v1")
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
public class UserController {
    private final AccountService accounts;
    public UserController(AccountService accounts) { this.accounts=accounts; }
    @GetMapping("/me")
    public UserResponse own(@AuthenticationPrincipal AccountPrincipal principal) { return new UserResponse(accounts.ownProfile(principal.getUserId())); }
    @PatchMapping(value="/me",consumes="application/json")
    public UserResponse updateOwn(@AuthenticationPrincipal AccountPrincipal principal,@Valid @RequestBody ProfileUpdateRequest body,
                                  @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new UserResponse(accounts.updateOwnProfile(principal.getUserId(),body.getDisplayName(),body.getPhone(),body.getAddress(),key));
    }
    @GetMapping("/users")
    public UsersPageResponse list(@AuthenticationPrincipal AccountPrincipal principal,@RequestParam(required=false) Role role,
                                   @RequestParam(required=false) AccountStatus status,@RequestParam(defaultValue="") String q,
                                   @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
                                   @RequestParam(defaultValue="createdAt") String sort) {
        return new UsersPageResponse(accounts.listUsers(principal.getUserId(),role,status,q,page,size,sort));
    }
    @GetMapping("/users/{id}")
    public UserResponse find(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id) {
        return new UserResponse(accounts.getUser(principal.getUserId(),id));
    }
    @PostMapping(value="/users",consumes="application/json")
    public ResponseEntity<UserResponse> create(@AuthenticationPrincipal AccountPrincipal principal,@Valid @RequestBody CreateUserRequest body) {
        User user=accounts.createPrivileged(principal.getUserId(),body.getEmail(),body.getPassword(),body.getDisplayName(),body.getRole());
        return ResponseEntity.created(URI.create("/api/v1/users/"+user.getId())).body(new UserResponse(user));
    }
    @PatchMapping(value="/users/{id}",consumes="application/json")
    public UserResponse update(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
                               @Valid @RequestBody ProfileUpdateRequest body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new UserResponse(accounts.updateAdministrativeProfile(principal.getUserId(),id,body.getDisplayName(),body.getPhone(),body.getAddress(),key));
    }
    @PostMapping(value="/users/{id}/status",consumes="application/json")
    public UserResponse status(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
                               @Valid @RequestBody StatusChangeRequest body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new UserResponse(accounts.changeStatus(principal.getUserId(),id,body.getStatus(),body.getReason(),key));
    }
}

