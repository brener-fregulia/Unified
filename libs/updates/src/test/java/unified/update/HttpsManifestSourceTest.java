package unified.update;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The bounds of a request, against a server on the loopback interface. */
class HttpsManifestSourceTest {
    private HttpServer server;
    private final ExecutorService threads = Executors.newCachedThreadPool();
    private final List<String> seen = Collections.synchronizedList(new ArrayList<>());
    private HttpsManifestSource source;

    @BeforeEach
    void serve() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(threads);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            seen.add(path);
            switch (path) {
                case "/ok", "/large", "/limit" -> {
                    assertEquals("Unified/26.3.0", exchange.getRequestHeaders().getFirst("User-Agent"));
                    assertFalse(exchange.getRequestHeaders().containsKey("Cookie"));
                    byte[] body = new byte[path.equals("/ok") ? 10 : path.equals("/limit") ? 65536 : 65537];
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
                case "/moved" -> {
                    exchange.getResponseHeaders().add("Location", "/ok");
                    exchange.sendResponseHeaders(302, -1);
                }
                case "/slow" -> {
                    exchange.sendResponseHeaders(200, 0);
                    try {
                        for (int i = 0; i < 100; i++) {
                            exchange.getResponseBody().write(1);
                            exchange.getResponseBody().flush();
                            Thread.sleep(100);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                default -> exchange.sendResponseHeaders(404, -1);
            }
            exchange.close();
        });
        server.start();
        source = new HttpsManifestSource(URI.create("http://" + server.getAddress().getAddress().getHostAddress() + ":"
                + server.getAddress().getPort() + "/"), "26.3.0", Duration.ofSeconds(1));
    }

    @AfterEach
    void stop() {
        server.stop(0);
        threads.shutdownNow();
    }

    @Test
    void allFilesOrNone() throws Exception {
        byte[][] files = source.fetch("ok", "limit");
        assertArrayEquals(new byte[10], files[0]);
        assertEquals(65536, files[1].length);
        assertThrows(IOException.class, () -> source.fetch("ok", "missing"));
    }

    @Test
    void tooLargeRedirectedAndSlowAnswersFail() {
        assertThrows(IOException.class, () -> source.fetch("large"));
        assertThrows(IOException.class, () -> source.fetch("moved"));
        assertEquals(List.of("/large", "/moved"), seen, "a redirect is never followed");
        long start = System.nanoTime();
        assertThrows(IOException.class, () -> source.fetch("slow"));
        assertTrue(System.nanoTime() - start < Duration.ofSeconds(5).toNanos(), "the body is bounded in time too");
    }

    @Test
    void productionIsTheProjectsRepositoryOverHttps() {
        assertEquals("https", HttpsManifestSource.PRODUCTION.getScheme());
        assertTrue(HttpsManifestSource.PRODUCTION.toString()
                .startsWith("https://raw.githubusercontent.com/brener-fregulia/Unified/"));
        new HttpsManifestSource("26.3.0");
    }
}
