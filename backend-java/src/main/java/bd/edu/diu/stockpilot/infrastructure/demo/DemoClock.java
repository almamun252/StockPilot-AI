package bd.edu.diu.stockpilot.infrastructure.demo;
import java.time.*;
/** Thread-confined replay time seeds historical operations; normal requests always use the live clock. */
public final class DemoClock extends Clock {
    private final ThreadLocal<Instant> replay;
    private final ZoneId zone;
    public DemoClock(){this(ZoneOffset.UTC,new ThreadLocal<>());}
    private DemoClock(ZoneId zone,ThreadLocal<Instant> replay){this.zone=java.util.Objects.requireNonNull(zone);this.replay=replay;}
    @Override public ZoneId getZone(){return zone;}
    @Override public Clock withZone(ZoneId zone){return new DemoClock(zone,replay);}
    @Override public Instant instant(){Instant value=replay.get();return value==null?Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS):value;}
    public Scope at(Instant time){return new Scope(time);}
    public final class Scope implements AutoCloseable {
        private final Instant previous;
        private Scope(Instant time){previous=replay.get();replay.set(time);}
        @Override public void close(){if(previous==null){replay.remove();}else{replay.set(previous);}}
    }
}
