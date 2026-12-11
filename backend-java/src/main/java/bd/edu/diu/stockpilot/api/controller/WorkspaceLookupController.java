package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.application.account.WorkspaceLookupService;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import java.util.List;
import java.util.Map;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public final class WorkspaceLookupController {
    private final WorkspaceLookupService service;

    public WorkspaceLookupController(WorkspaceLookupService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/workspace/lookup")
    public List<Map<String, Object>> find(
            @AuthenticationPrincipal AccountPrincipal actor,
            @RequestParam String kind,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return service.find(actor.getUserId(), kind, q, page, size);
    }
}
