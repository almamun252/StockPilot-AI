package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.security.AccountPrincipal;
import bd.edu.diu.stockpilot.service.ProductConversation;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/v12/chats")
public final class ProductChatController {
    private final ProductConversation chats;
    public ProductChatController(ProductConversation chats) { this.chats=chats; }

    @GetMapping
    public List<Map<String,Object>> list(@AuthenticationPrincipal AccountPrincipal user,@RequestParam String stockType,@RequestParam String stockId) {
        return chats.list(user.getUserId(),stockType,stockId);
    }

    @GetMapping("/context")
    public Map<String,Object> context(@AuthenticationPrincipal AccountPrincipal user,@RequestParam String stockType,@RequestParam String stockId,
        @RequestParam(defaultValue="") String marketId) {
        return chats.context(user.getUserId(),stockType,stockId,marketId);
    }

    @PostMapping
    public Map<String,Object> create(@AuthenticationPrincipal AccountPrincipal user,@RequestBody Map<String,Object> body) {
        return chats.create(user.getUserId(),body);
    }

    @GetMapping("/{id}")
    public Map<String,Object> read(@AuthenticationPrincipal AccountPrincipal user,@PathVariable String id) {
        return chats.read(user.getUserId(),id);
    }

    @PatchMapping("/{id}")
    public Map<String,Object> update(@AuthenticationPrincipal AccountPrincipal user,@PathVariable String id,@RequestBody Map<String,Object> body) {
        return chats.update(user.getUserId(),id,body);
    }

    @DeleteMapping("/{id}")
    public Map<String,Object> delete(@AuthenticationPrincipal AccountPrincipal user,@PathVariable String id) {
        chats.delete(user.getUserId(),id);
        return Map.of("deleted",true);
    }

    @PostMapping("/{id}/messages")
    public Map<String,Object> send(@AuthenticationPrincipal AccountPrincipal user,@PathVariable String id,@RequestBody Map<String,Object> body) {
        return chats.send(user.getUserId(),id,body);
    }
}

