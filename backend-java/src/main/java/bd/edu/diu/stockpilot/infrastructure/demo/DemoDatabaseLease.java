package bd.edu.diu.stockpilot.infrastructure.demo;
import java.nio.file.*;
import java.nio.channels.*;
import java.util.*;

/** A process lifetime OS lock also protects reset; only an internal rebuild may share its own lease. */
public final class DemoDatabaseLease implements AutoCloseable {
    private static final Map<Path,State> held=new HashMap<>();
    private static final ThreadLocal<Boolean> rebuild=ThreadLocal.withInitial(()->false);
    private static final class State {
        final FileChannel channel;final FileLock lock;final Thread owner=Thread.currentThread();int references=1;
        State(FileChannel channel,FileLock lock){this.channel=channel;this.lock=lock;}
    }
    private final Path key;private State state;
    private DemoDatabaseLease(Path key,State state){this.key=key;this.state=state;}
    public static boolean rebuilding(){return rebuild.get();}
    static void rebuilding(boolean value){if(value){rebuild.set(true);}else{rebuild.remove();}}
    public static synchronized DemoDatabaseLease acquire(DemoEnvironment demo) throws Exception {
        if(!demo.enabled()){return new DemoDatabaseLease(null,null);}
        Path path=demo.database().resolveSibling(".demo-runtime.lock");Files.createDirectories(path.getParent());
        if(Files.isSymbolicLink(path)){throw new IllegalStateException("Unsafe demo lock path");}
        State old=held.get(path);
        if(old!=null){if(!rebuilding() || old.owner!=Thread.currentThread()){throw new IllegalStateException("Demo backend is active; stop it before reset/startup");}old.references++;return new DemoDatabaseLease(path,old);}
        FileChannel channel=FileChannel.open(path,StandardOpenOption.CREATE,StandardOpenOption.WRITE);
        try {FileLock lock=channel.tryLock();if(lock==null){throw new IllegalStateException("Demo backend is active; stop it before reset/startup");}State created=new State(channel,lock);held.put(path,created);return new DemoDatabaseLease(path,created);}
        catch(Exception error){channel.close();throw error;}
    }
    @Override public void close() throws Exception {synchronized(DemoDatabaseLease.class){if(state==null){return;}State previous=state;state=null;if(--previous.references==0){held.remove(key);previous.lock.release();previous.channel.close();}}}
}
