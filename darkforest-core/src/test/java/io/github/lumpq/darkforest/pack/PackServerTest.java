package io.github.lumpq.darkforest.pack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackServerTest {
    @TempDir
    Path tempDir;

    @Test
    void onlyServesConfiguredArchiveAndIncludesItsIntegrityHash() throws Exception {
        Path zip = tempDir.resolve("Darkforest-pack.zip");
        byte[] bytes = "test zip bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(zip, bytes);
        PackServer server = new PackServer();
        server.start("127.0.0.1", 0, 1024, () -> zip);
        try {
            HttpClient client = HttpClient.newHttpClient();
            HttpResponse<byte[]> response = client.send(request(server, "/Darkforest-pack.zip", "GET"),
                    HttpResponse.BodyHandlers.ofByteArray());

            String sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes));
            assertEquals(200, response.statusCode());
            assertArrayEquals(bytes, response.body());
            assertEquals(sha1, response.headers().firstValue("X-Content-SHA1").orElseThrow());
            assertEquals("\"" + sha1 + "\"", response.headers().firstValue("ETag").orElseThrow());

            HttpResponse<byte[]> head = client.send(request(server, "/Darkforest-pack.zip", "HEAD"),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, head.statusCode());
            assertEquals(bytes.length, Integer.parseInt(head.headers().firstValue("Content-Length").orElseThrow()));
            assertEquals(0, head.body().length);

            HttpResponse<byte[]> traversal = client.send(request(server, "/../server.properties", "GET"),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(404, traversal.statusCode());
            assertFalse(PackServer.matchesResourcePath("/other.zip", zip));
            assertTrue(PackServer.matchesResourcePath("/Darkforest-pack.zip", zip));
        } finally {
            server.stop();
        }
    }

    @Test
    void rejectsUnsupportedMethodsAndArchivesAboveConfiguredLimit() throws Exception {
        Path zip = tempDir.resolve("large-pack.zip");
        Files.write(zip, new byte[16]);
        PackServer server = new PackServer();
        server.start("127.0.0.1", 0, 8, () -> zip);
        try {
            HttpClient client = HttpClient.newHttpClient();
            HttpResponse<byte[]> post = client.send(request(server, "/large-pack.zip", "POST"),
                    HttpResponse.BodyHandlers.ofByteArray());
            HttpResponse<byte[]> tooLarge = client.send(request(server, "/large-pack.zip", "GET"),
                    HttpResponse.BodyHandlers.ofByteArray());

            assertEquals(405, post.statusCode());
            assertEquals("GET, HEAD", post.headers().firstValue("Allow").orElseThrow());
            assertEquals(413, tooLarge.statusCode());
        } finally {
            server.stop();
        }
    }

    private HttpRequest request(PackServer server, String path, String method) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
    }
}