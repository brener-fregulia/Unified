package unified.update;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import unified.release.ReleaseJson;

/**
 * Bounded HTTPS GETs (administration specification §8.2): 5 s to connect, 10 s for all files together, 64 KiB each, no
 * redirect, no cookie, and nothing sent but the request and {@code User-Agent: Unified/<version>}.
 */
public final class HttpsManifestSource implements ManifestSource {
    /**
     * The project's own repository, compiled in. The manifests are files of the repository and not release assets: a
     * published release is immutable (Q-UPD10), and a manifest is renewed without one (Q-UPD8).
     */
    static final URI PRODUCTION = URI.create("https://raw.githubusercontent.com/brener-fregulia/Unified/main/updates/");
    private static final Duration CONNECT = Duration.ofSeconds(5);
    private static final Duration TOTAL = Duration.ofSeconds(10);

    private final URI base;
    private final String userAgent;
    private final Duration total;

    public HttpsManifestSource(String version) {
        this(PRODUCTION, version, TOTAL);
        if (!"https".equals(base.getScheme())) {
            throw new IllegalArgumentException("not HTTPS: " + base);
        }
    }

    /** For unit tests, which serve fixtures from the loopback interface. */
    HttpsManifestSource(URI base, String version, Duration total) {
        this.base = base;
        this.userAgent = "Unified/" + version;
        this.total = total;
    }

    @Override
    public byte[][] fetch(String... names) throws IOException {
        long deadline = System.nanoTime() + total.toNanos();
        HttpClient client = HttpClient.newBuilder().connectTimeout(CONNECT).followRedirects(HttpClient.Redirect.NEVER)
                .build();
        try {
            byte[][] files = new byte[names.length][];
            for (int i = 0; i < names.length; i++) {
                files[i] = fetch(client, names[i], deadline);
            }
            return files;
        } finally {
            client.shutdownNow(); // also drops an answer that is still arriving
        }
    }

    private byte[] fetch(HttpClient client, String name, long deadline) throws IOException {
        long left = Math.max(1, deadline - System.nanoTime());
        HttpRequest request = HttpRequest.newBuilder(base.resolve(name)).timeout(Duration.ofNanos(left))
                .header("User-Agent", userAgent).GET().build();
        CompletableFuture<HttpResponse<byte[]>> answer = client.sendAsync(request, info -> info.statusCode() == 200
                ? new Limited() : HttpResponse.BodySubscribers.replacing(new byte[0]));
        try {
            HttpResponse<byte[]> response = answer.get(left, TimeUnit.NANOSECONDS);
            if (response.statusCode() != 200) {
                throw new IOException(name + ": HTTP " + response.statusCode());
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(name + ": stopped", e);
        } catch (TimeoutException e) {
            throw new IOException(name + ": no complete answer in " + total.toSeconds() + " s", e);
        } catch (ExecutionException e) {
            throw new IOException(name + ": " + e.getCause(), e.getCause());
        } finally {
            answer.cancel(true);
        }
    }

    /** Collects a body of at most {@link ReleaseJson#MAX_BYTES} and stops reading at the first byte more. */
    private static final class Limited implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;

        @Override
        public CompletionStage<byte[]> getBody() {
            return body;
        }

        @Override
        public void onSubscribe(Flow.Subscription s) {
            subscription = s;
            s.request(1);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            for (ByteBuffer buffer : buffers) {
                if (bytes.size() + buffer.remaining() > ReleaseJson.MAX_BYTES) {
                    subscription.cancel();
                    body.completeExceptionally(new IOException("larger than " + ReleaseJson.MAX_BYTES + " bytes"));
                    return;
                }
                byte[] part = new byte[buffer.remaining()];
                buffer.get(part);
                bytes.writeBytes(part);
            }
            subscription.request(1);
        }

        @Override
        public void onError(Throwable error) {
            body.completeExceptionally(error);
        }

        @Override
        public void onComplete() {
            body.complete(bytes.toByteArray());
        }
    }
}
