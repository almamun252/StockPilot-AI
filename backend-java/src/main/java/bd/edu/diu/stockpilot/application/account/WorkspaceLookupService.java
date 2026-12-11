package bd.edu.diu.stockpilot.application.account;

import bd.edu.diu.stockpilot.repository.WorkspaceLookup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import java.util.Map;

@Service
public final class WorkspaceLookupService {
    private final AccountService accounts;
    private final WorkspaceLookup lookup;
    private final TransactionTemplate transactions;

    // Constructor injection lets authorization depend on a lookup interface rather than JDBC.
    public WorkspaceLookupService(AccountService accounts, WorkspaceLookup lookup,
                                  TransactionTemplate transactions) {
        this.accounts = accounts;
        this.lookup = lookup;
        this.transactions = transactions;
    }

    public List<Map<String, Object>> find(String actor, String kind, String query, int page, int size) {
        if (query == null || query.length() > 120 || page < 0 || page > 100000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid lookup page or search");
        }
        return transactions.execute(transaction -> {
            var user = accounts.requireActive(actor).getUser();
            return lookup.find(actor, user.getRole().name(), kind, query, page, size);
        });
    }
}
