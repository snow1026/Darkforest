package io.github.lumpq.darkforest.pack;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/** 선택 기능: 서버 안에서 리소스팩 zip 을 직접 내려주는 아주 작은 HTTP 서버 (pack.yml host) */
final class PackServer {
    private HttpServer server;
    private ExecutorService executor;

    synchronized void start(String bind, int port, Supplier<Path> zip) throws IOException {
        stop();
        server = HttpServer.create(new InetSocketAddress(bind, port), 0);
        server.createContext("/", ex -> {
            try {
                String method = ex.getRequestMethod();
                Path file = zip.get();
                if (file == null || !Files.isRegularFile(file) || !(method.equals("GET") || method.equals("HEAD"))) {
                    ex.sendResponseHeaders(404, -1);
                    return;
                }
                byte[] data = Files.readAllBytes(file);
                ex.getResponseHeaders().set("Content-Type", "application/zip");
                if (method.equals("HEAD")) {
                    ex.getResponseHeaders().set("Content-Length", String.valueOf(data.length));
                    ex.sendResponseHeaders(200, -1);
                    return;
                }
                ex.sendResponseHeaders(200, data.length);
                ex.getResponseBody().write(data);
            } finally {
                ex.close();
            }
        });
        executor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "Darkforest-PackServer");
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(executor);
        server.start();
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
