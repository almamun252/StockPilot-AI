package bd.edu.diu.stockpilot.application.account;

import bd.edu.diu.stockpilot.domain.user.User;
import java.util.List;

public final class UserPage {
    private final List<User> items;
    private final int page;
    private final int size;
    private final long total;
    public UserPage(List<User> items, int page, int size, long total) {
        this.items = List.copyOf(items); this.page = page; this.size = size; this.total = total;
    }
    public List<User> getItems() { return items; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public long getTotal() { return total; }
}

