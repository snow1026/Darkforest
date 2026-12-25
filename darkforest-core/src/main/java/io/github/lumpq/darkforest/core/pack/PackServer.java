package io.github.lumpq.darkforest.core.pack;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 선택 기능: 서버 안에서 리소스팩 zip 을 직접 내려주는 아주 작은 HTTP 서버 (pack.yml host) */
final class PackServer {
    private static final int BACKLOG = 16;
    private static final int WORKERS = 2;
    private static final int QUEUED_REQUESTS = 16;
    private HttpServer server;
    private ExecutorService executor;
    private Logger logger;
    private volatile HashCache hashCache;
    private final AtomicLong lastQueueWarning = new AtomicLong();

    private record HashCache(Path path, long size, FileTime modified, String sha1) {}

    synchronized void start(String bind, int port, long maxPackSizeBytes, Supplier<Path> zip, Logger logger) throws IOException {
        stop();
        this.logger = logger;
        HttpServer nextServer = HttpServer.create(new InetSocketAddress(bind, port), BACKLOG);
        nextServer.createContext("/", exchange -> serve(exchange, zip, maxPackSizeBytes));
        ThreadPoolExecutor nextExecutor = new ThreadPoolExecutor(WORKERS, WORKERS, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUED_REQUESTS), r -> {
            Thread t = new Thread(r, "Darkforest-PackServer");
            t.setDaemon(true);
            return t;
        }, (task, pool) -> {
            long now = System.nanoTime();
            long previous = lastQueueWarning.get();
            if (now - previous >= TimeUnit.SECONDS.toNanos(10)
                    && lastQueueWarning.compareAndSet(previous, now)) {
                logger.warning("[pack] HTTP 요청 대기열이 가득 차 요청을 거부했습니다.");
            }
        });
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

    private void serve(com.sun.net.httpserver.HttpExchange exchange, Supplier<Path> zip, long maxPackSizeBytes) {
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
            String sha1 = cachedSha1(file, size);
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
        } catch (IOException e) {
            if (logger != null) logger.log(Level.FINE, "[pack] 리소스팩 HTTP 전송을 완료하지 못했습니다.", e);
        } catch (RuntimeException e) {
            if (logger != null) logger.log(Level.WARNING, "[pack] 리소스팩 HTTP 요청 처리에 실패했습니다.", e);
        }
    }

    private String cachedSha1(Path file, long size) throws IOException {
        Path normalized = file.toAbsolutePath().normalize();
        FileTime modified = Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS);
        HashCache cached = hashCache;
        if (cached != null && cached.path().equals(normalized) && cached.size() == size
                && cached.modified().equals(modified)) return cached.sha1();
        synchronized (this) {
            cached = hashCache;
            if (cached != null && cached.path().equals(normalized) && cached.size() == size
                    && cached.modified().equals(modified)) return cached.sha1();
            String sha1 = PackBuilder.sha1(file);
            hashCache = new HashCache(normalized, size, modified, sha1);
            return sha1;
        }
    }

    String sha1(Path file) throws IOException {
        return cachedSha1(file, Files.size(file));
    }

    static boolean matchesResourcePath(String requestPath, Path file) {
        return requestPath != null && file != null
                && requestPath.equals("/" + file.getFileName());
    }

    synchronized int port() {
        return server == null ? -1 : server.getAddress().getPort();
    }

    synchronized void stop() {
        hashCache = null;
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
