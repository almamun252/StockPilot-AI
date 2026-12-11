package bd.edu.diu.stockpilot.api.controller;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.infrastructure.ai.AISettings;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.function.Function;
@RestController
@RequestMapping("/api/v1/me/ai-settings")
public final class UserAISettingsController {
    private final UserAISettingsService settings;
    private final Function<AISettings,String> connection;
    public UserAISettingsController(UserAISettingsService settings,Function<AISettings,String> connection){this.settings=settings;this.connection=connection;}
    public static final class Save {
        @NotBlank @Size(min=16,max=512) private String apiKey;
        public Save() { }
        public String getApiKey(){return apiKey;}
        public void setApiKey(String value){apiKey=value;}
    }
    @GetMapping public Map<String,Object> status(@AuthenticationPrincipal AccountPrincipal p){return settings.status(p.getUserId());}
    @PutMapping(consumes="application/json") public Map<String,Object> save(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Save body){return settings.save(p.getUserId(),body.getApiKey());}
    @DeleteMapping public Map<String,Object> remove(@AuthenticationPrincipal AccountPrincipal p){return settings.remove(p.getUserId());}
    @PostMapping("/test") public Map<String,Object> test(@AuthenticationPrincipal AccountPrincipal p){return settings.test(p.getUserId(),connection);}
}
