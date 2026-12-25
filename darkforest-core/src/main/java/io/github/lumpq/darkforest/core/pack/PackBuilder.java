package io.github.lumpq.darkforest.core.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import io.github.lumpq.darkforest.core.version.pack.PackFormat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** pack/ 폴더를 읽어 변환기들로 변환하고 리소스팩 zip 으로 묶습니다. 같은 입력이면 항상 같은 zip(같은 sha1)이 나옵니다. */
public final class PackBuilder {

    public record Result(int files, int glyphs, long bytes, String sha1, long millis, List<String> warnings, Path zip) {}

    private final Map<String, PackType> types;

    PackBuilder(Map<String, PackType> types) { this.types = types; }

    Result build(PackConfig cfg, Path packDir, GlyphRegistry glyphs, Path zip, Path dataDir, Logger log) throws IOException {
        long start = System.currentTimeMillis();
        glyphs.beginBuild();
        BuildContext ctx = new BuildContext(cfg, glyphs, log);

        // 1) 폴더별 변환 (pack.yml types 의 순서대로)
        for (Map.Entry<String, String> en : cfg.types.entrySet()) {
            String folder = en.getKey();
            PackType type = types.get(en.getValue());
            Path dir = packDir.resolve(folder);
            if (!Files.isDirectory(dir)) continue;
            if (type == null) {
                ctx.warn("폴더 '" + folder + "' 의 변환기 '" + en.getValue() + "' 를 찾을 수 없습니다.");
                continue;
            }
            List<PackType.SourceFile> files = scan(dir);
            if (files.isEmpty()) continue;
            try {
                type.build(ctx, folder, files);
            } catch (IOException | RuntimeException e) {
                ctx.warn("폴더 '" + folder + "' 변환 중 오류: " + e);
            }
        }

        // 2) 글꼴 (space + 모든 글리프), sounds.json
        JsonArray providers = new JsonArray();
        providers.add(SpaceFont.provider());
        providers.addAll(ctx.fontProviders());
        JsonObject font = new JsonObject();
        font.add("providers", providers);
        ctx.putJson(ctx.assetPath("font/" + cfg.font + ".json"), font);
        if (!ctx.sounds().keySet().isEmpty()) ctx.putJson(ctx.assetPath("sounds.json"), ctx.sounds());

        // 3) pack.mcmeta, pack.png
        ctx.putJson("pack.mcmeta", mcmeta(cfg));
        Path icon = packDir.resolve("pack.png");
        if (Files.isRegularFile(icon)) ctx.copy("pack.png", icon);

        // 4) 추가 폴더 (플러그인 폴더 기준, 안의 구조가 zip 구조)
        for (String extra : cfg.extraDirs) {
            Path dir = dataDir.resolve(extra);
            if (!Files.isDirectory(dir)) {
                ctx.warn("extra-dirs 폴더가 없습니다: " + extra);
                continue;
            }
            for (PackType.SourceFile f : scan(dir)) ctx.copy(f.fileName(), f.path());
        }

        // 5) zip 쓰기
        Files.createDirectories(zip.toAbsolutePath().getParent());
        Path temp = zip.resolveSibling(zip.getFileName() + ".tmp");
        try {
            try (OutputStream os = Files.newOutputStream(temp);
                 ZipOutputStream zos = new ZipOutputStream(os, StandardCharsets.UTF_8)) {
                zos.setLevel(cfg.compress ? Deflater.BEST_COMPRESSION : Deflater.NO_COMPRESSION);
                for (Map.Entry<String, byte[]> en : ctx.entries().entrySet()) {
                    ZipEntry ze = new ZipEntry(en.getKey());
                    ze.setTimeLocal(LocalDateTime.of(2020, 1, 1, 0, 0));   // 항상 같은 시간 -> 같은 입력이면 같은 sha1
                    zos.putNextEntry(ze);
                    zos.write(en.getValue());
                    zos.closeEntry();
                }
            }
            try {
                Files.move(temp, zip, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, zip, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        glyphs.save();

        return new Result(ctx.entries().size(), glyphs.all().size(), Files.size(zip), sha1(zip),
                System.currentTimeMillis() - start, List.copyOf(ctx.warnings()), zip);
    }

    private static JsonObject mcmeta(PackConfig cfg) {
        JsonObject pack = new JsonObject();
        pack.addProperty("description", cfg.description);
        if (cfg.mcmetaModern) {
            pack.add("min_format", formatJson(cfg.minFormat));
            pack.add("max_format", formatJson(cfg.maxFormat));
        }
        JsonObject root = new JsonObject();
        root.add("pack", pack);
        return root;
    }

    static JsonElement formatJson(PackFormat format) {
        if (format.minor() == null) return new JsonPrimitive(format.major());
        JsonArray value = new JsonArray();
        value.add(format.major());
        value.add(format.minor());
        return value;
    }

    /** 폴더 안의 모든 파일 (숨김 파일 제외). rel = 확장자를 뺀 상대 경로 */
    static List<PackType.SourceFile> scan(Path dir) throws IOException {
        List<PackType.SourceFile> out = new ArrayList<>();
        try (Stream<Path> s = Files.walk(dir)) {
            s.filter(Files::isRegularFile).sorted().forEach(p -> {
                String name = p.getFileName().toString();
                if (name.startsWith(".") || name.endsWith("~")) return;
                String rel = dir.relativize(p).toString().replace('\\', '/');
                int dot = rel.lastIndexOf('.');
                int slash = rel.lastIndexOf('/');
                String ext = dot > slash ? rel.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
                String base = dot > slash ? rel.substring(0, dot) : rel;
                out.add(new PackType.SourceFile(p, base, ext));
            });
        }
        return out;
    }

    static String sha1(Path file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[8192];
            try (InputStream input = Files.newInputStream(file)) {
                int read;
                while ((read = input.read(buffer)) != -1) md.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }
}
