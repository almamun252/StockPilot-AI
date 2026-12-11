package bd.edu.diu.stockpilot.infrastructure.ai;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
/** Cancels oversized network responses before they can exhaust application memory. */
final class BoundedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
    private final CompletableFuture<byte[]> result=new CompletableFuture<>();
    private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    private Flow.Subscription subscription;
    public CompletionStage<byte[]> getBody() { return result; }
    public void onSubscribe(Flow.Subscription subscription) { this.subscription=subscription; subscription.request(1); }
    public void onNext(List<ByteBuffer> buffers) {
        for (ByteBuffer buffer:buffers) {
            if (bytes.size()+buffer.remaining()>65536) { subscription.cancel(); result.completeExceptionally(new IllegalArgumentException("Response too large")); return; }
            byte[] part=new byte[buffer.remaining()]; buffer.get(part); bytes.writeBytes(part);
        }
        subscription.request(1);
    }
    public void onError(Throwable error) { result.completeExceptionally(new IllegalStateException("Provider transport failed")); }
    public void onComplete() { result.complete(bytes.toByteArray()); }
}
