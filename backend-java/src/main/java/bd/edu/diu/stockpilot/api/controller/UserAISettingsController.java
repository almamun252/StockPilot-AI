package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.infrastructure.ai.GeminiProvider;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/me/ai-settings")
public final class UserAISettingsController {
    private final UserAISettingsService settings;
    private final GeminiProvider.Factory providers;

    public UserAISettingsController(UserAISettingsService settings,GeminiProvider.Factory providers) {
        this.settings=settings;
        this.providers=providers;
    }

    public record Configuration(String apiKey,String mode,String model,Boolean refresh) { }

    @GetMapping public Map<String,Object> status(@AuthenticationPrincipal AccountPrincipal principal) {
        return settings.status(principal.getUserId());
    }

    @PutMapping(consumes="application/json")
    public Map<String,Object> save(@AuthenticationPrincipal AccountPrincipal principal,@RequestBody Configuration body) {
        return settings.save(principal.getUserId(),body.apiKey(),body.mode(),body.model());
    }

    @DeleteMapping public Map<String,Object> remove(@AuthenticationPrincipal AccountPrincipal principal) {
        return settings.remove(principal.getUserId());
    }

    @PostMapping("/models")
    public Map<String,Object> discover(@AuthenticationPrincipal AccountPrincipal principal,@RequestBody Configuration body) {
        return settings.discover(principal.getUserId(),body.apiKey(),Boolean.TRUE.equals(body.refresh()),providers);
    }

    @PostMapping("/test")
    public Map<String,Object> test(@AuthenticationPrincipal AccountPrincipal principal,@RequestBody(required=false) Configuration body) {
        Configuration request=body==null?new Configuration(null,null,null,false):body;
        return settings.test(principal.getUserId(),request.apiKey(),request.mode(),request.model(),selected->providers.create(selected).testConnection());
    }

    @ExceptionHandler(ProviderFailure.class)
    public ResponseEntity<Map<String,String>> providerProblem(ProviderFailure failure) {
        int status=switch(failure.getStatus()) {
            case "AI_DISCOVERY_LIMITED","PROVIDER_RATE_LIMITED" -> 429;
            case "PROVIDER_NETWORK_FAILURE","PROVIDER_TIMEOUT","PROVIDER_UNAVAILABLE","INVALID_RESPONSE" -> 503;
            default -> 400;
        };
        return ResponseEntity.status(status).body(Map.of("code",failure.getStatus(),"message","Review your Gemini configuration"));
    }
}
