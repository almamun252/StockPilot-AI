package bd.edu.diu.stockpilot.application.catalog;
import java.util.List;
public final class CatalogPage<T> {
    private final List<T> items;
    private final int page;
    private final int size;
    private final long total;
    public CatalogPage(List<T> items,int page,int size,long total) {
        this.items=List.copyOf(items); this.page=page; this.size=size; this.total=total;
    }
    public List<T> getItems() { return items; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public long getTotal() { return total; }
}
