package dev.svmarvinthepa.statsviewer.modules.wrapped;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Tiny optional web server that serves only the generated {@code <token>.html} pages.
 * No directory listing, no other paths. For real use put a reverse proxy with HTTPS in front.
 */
public class WebServer {

    private static final Pattern PATH = Pattern.compile("^/([a-z0-9]{10,40}-[a-z]{2,8})\\.html$");

    private final File directory;
    private HttpServer server;

    public WebServer(File directory) {
        this.directory = directory;
    }

    public void start(String bind, int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(bind, port), 0);
        server.setExecutor(Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "StatsViewer-Wrapped-Web");
            t.setDaemon(true);
            return t;
        }));
        server.createContext("/", this::handle);
        server.start();
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    private void handle(HttpExchange ex) throws IOException {
        try (ex) {
            var m = PATH.matcher(ex.getRequestURI().getPath());
            if (!"GET".equals(ex.getRequestMethod()) || !m.matches()) {
                reply(ex, 404, "text/plain; charset=utf-8", "Niet gevonden".getBytes());
                return;
            }
            File file = new File(directory, m.group(1) + ".html");
            if (!file.isFile()) {
                reply(ex, 404, "text/plain; charset=utf-8", "Niet gevonden".getBytes());
                return;
            }
            ex.getResponseHeaders().add("X-Robots-Tag", "noindex");
            ex.getResponseHeaders().add("Cache-Control", "no-store");
            reply(ex, 200, "text/html; charset=utf-8", Files.readAllBytes(file.toPath()));
        }
    }

    private void reply(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().add("Content-Type", type);
        ex.sendResponseHeaders(code, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }
}
