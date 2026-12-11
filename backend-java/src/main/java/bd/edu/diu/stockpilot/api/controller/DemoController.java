package bd.edu.diu.stockpilot.api.controller;
import bd.edu.diu.stockpilot.infrastructure.demo.DemoDataInitializer;
import org.springframework.web.bind.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import java.util.Map;
@RestController
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
public final class DemoController {
    private final DemoDataInitializer demo;
    public DemoController(DemoDataInitializer demo){this.demo=demo;}
    @GetMapping("/api/v1/demo/status") public Map<String,Object> status(){return demo.status();}
}
