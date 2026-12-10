package bd.edu.diu.stockpilot.application.operations;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.security.*;
import java.time.Clock;
import java.util.*;
import java.util.function.Supplier;

/** One atomic mutation boundary; authorization runs before replay, never after it. */
public final class RecordedOperations {
    private final TransactionTemplate transactions;
    private final UserRepository users;
    private final StorageOperationsRepository audit;
    private final Clock clock;
    public RecordedOperations(TransactionTemplate transactions,UserRepository users,StorageOperationsRepository audit,Clock clock) {
        this.transactions=transactions; this.users=users; this.audit=audit; this.clock=clock;
    }
    public String execute(String actor,String operation,String key,Runnable authorize,Supplier<String> action,Object... fields) {
        if (key==null || !key.matches("[A-Za-z0-9_-]{8,128}")) { throw new AccountException(AccountException.Kind.PRECONDITION,"A bounded Idempotency-Key is required"); }
        String fingerprint=fingerprint(fields);
        return transactions.execute(status->{
            authorize.run();
            Optional<MutationReceipt> old=users.findReceipt(actor,operation,key);
            if (old.isPresent()) {
                if (!old.get().getRequestHash().equals(fingerprint)) { throw new AccountException(AccountException.Kind.CONFLICT,"Idempotency key conflicts with previous input"); }
                return old.get().getResultId();
            }
            String result=action.get();
            audit.complete(actor,operation,key,fingerprint,result,clock.instant());
            return result;
        });
    }
    private String fingerprint(Object[] fields) {
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for (Object field:fields) {
                byte[] value=String.valueOf(field).getBytes(StandardCharsets.UTF_8);
                digest.update((byte)(field==null ? 0 : 1)); digest.update(ByteBuffer.allocate(4).putInt(value.length).array()); digest.update(value);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) { throw new IllegalStateException("SHA256 unavailable",error); }
    }
}
