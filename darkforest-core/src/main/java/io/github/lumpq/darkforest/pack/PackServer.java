package io.github.lumpq.darkforest.pack;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** 선택 기능: 서버 안에서 리소스팩 zip 을 직접 내려주는 아주 작은 HTTP 서버 (pack.yml host) */
final class PackServer {
    private static final int BACKLOG = 16;
    private static final int WORKERS = 2;
    private static final int QUEUED_REQUESTS = 16;
    private HttpServer server;
    private ExecutorService executor;

    synchronized void start(String bind, int port, long maxPackSizeBytes, Supplier<Path> zip) throws IOException {
        stop();
        HttpServer nextServer = HttpServer.create(new InetSocketAddress(bind, port), BACKLOG);
        nextServer.createContext("/", exchange -> serve(exchange, zip, maxPackSizeBytes));
        ThreadPoolExecutor nextExecutor = new ThreadPoolExecutor(WORKERS, WORKERS, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUED_REQUESTS), r -> {
            Thread t = new Thread(r, "Darkforest-PackServer");
            t.setDaemon(true);
            return t;
        }, new ThreadPoolExecutor.CallerRunsPolicy());
        nextServer.setExecutor(nextExecutor);
        try {
            nextServer.start();
            server = nextServer;
            executor = nextExecutor;
        } catch (RuntimeException e) {
            nextServer.stop(0);
            nextExecutor.shutdownNow();
            throw e;
        }
    }

    private static void serve(com.sun.net.httpserver.HttpExchange exchange, Supplier<Path> zip, long maxPackSizeBytes) {
        try (exchange) {
            String method = exchange.getRequestMethod();
            if (!method.equals("GET") && !method.equals("HEAD")) {
                exchange.getResponseHeaders().set("Allow", "GET, HEAD");
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            Path file = zip.get();
            if (file == null || !matchesResourcePath(exchange.getRequestURI().getPath(), file)
                    || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            long size = Files.size(file);
            if (size > maxPackSizeBytes) {
                exchange.sendResponseHeaders(413, -1);
                return;
            }
            String sha1 = PackBuilder.sha1(file);
            exchange.getResponseHeaders().set("Content-Type", "application/zip");
            exchange.getResponseHeaders().set("Content-Length", Long.toString(size));
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.getResponseHeaders().set("ETag", "\"" + sha1 + "\"");
            exchange.getResponseHeaders().set("X-Content-SHA1", sha1);
            if (method.equals("HEAD")) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }

            exchange.sendResponseHeaders(200, size);
            try (InputStream input = Files.newInputStream(file);
                 OutputStream output = exchange.getResponseBody()) {
                input.transferTo(output);
            }
        } catch (IOException | RuntimeException ignored) {
            // The exchange is closed below; a client disconnect should not stop the hosting service.
        }
    }

    static boolean matchesResourcePath(String requestPath, Path file) {
        return requestPath != null && file != null
                && requestPath.equals("/" + file.getFileName());
    }

    synchronized int port() {
        return server == null ? -1 : server.getAddress().getPort();
    }

    synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }
}
