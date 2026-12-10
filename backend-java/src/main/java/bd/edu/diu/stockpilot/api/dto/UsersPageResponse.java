package bd.edu.diu.stockpilot.api.dto;

import bd.edu.diu.stockpilot.application.account.UserPage;
import bd.edu.diu.stockpilot.domain.user.User;
import java.util.*;

public final class UsersPageResponse {
    private final List<UserResponse> items;
    private final int page;
    private final int size;
    private final long total;
    public UsersPageResponse(UserPage source) {
        List<UserResponse> responses=new ArrayList<>();
        for (User user:source.getItems()) { responses.add(new UserResponse(user)); }
        items=List.copyOf(responses); page=source.getPage(); size=source.getSize(); total=source.getTotal();
    }
    public List<UserResponse> getItems() { return items; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public long getTotal() { return total; }
}

