package io.github.lumpq.darkforest.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.logging.Logger;

/** 팩을 만드는 동안 변환기들이 공유하는 작업 공간 (zip 안에 들어갈 파일 모음, 글꼴 provider, 경고 등) */
public final class BuildContext {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private final PackConfig config;
    private final GlyphRegistry glyphs;
    private final Logger log;
    private final TreeMap<String, byte[]> entries = new TreeMap<>();
    private final JsonArray fontProviders = new JsonArray();
    private final JsonObject sounds = new JsonObject();
    private final Set<String> textures = new HashSet<>();
    private final Set<String> models = new HashSet<>();
    private final List<String> warnings = new ArrayList<>();

    BuildContext(PackConfig config, GlyphRegistry glyphs, Logger log) {
        this.config = config;
        this.glyphs = glyphs;
        this.log = log;
    }

    public PackConfig config() { return config; }
    public GlyphRegistry glyphs() { return glyphs; }
    public String ns() { return config.namespace; }
    public Logger log() { return log; }

    /** assets/<namespace>/<sub> */
    public String assetPath(String sub) { return "assets/" + config.namespace + "/" + sub; }

    public PackConfig.Options options(String handler, String folder, String path) {
        return config.options(handler, folder, path);
    }

    // ------------------------------------------------------------ 파일 추가
    public void put(String zipPath, byte[] data) { entries.put(zipPath, data); }

    public void putText(String zipPath, String text) { put(zipPath, text.getBytes(StandardCharsets.UTF_8)); }

    public void putJson(String zipPath, JsonElement json) { putText(zipPath, GSON.toJson(json)); }

    public void copy(String zipPath, Path file) throws IOException { put(zipPath, Files.readAllBytes(file)); }

    public String toJson(JsonElement json) { return GSON.toJson(json); }

    // ------------------------------------------------------------ 글꼴 / 소리 / 등록 정보
    public void addFontProvider(JsonObject provider) { fontProviders.add(provider); }

    JsonArray fontProviders() { return fontProviders; }

    /** sounds.json 의 이벤트 목록 (여러 변환기가 같이 채울 수 있음) */
    public JsonObject sounds() { return sounds; }

    /** 팩에 들어간 텍스처/모델을 "<폴더>/<경로>" 로 기록 (모델 json 안의 짧은 경로를 자동 보정할 때 사용) */
    public void texture(String id) { textures.add(id); }
    public boolean hasTexture(String id) { return textures.contains(id); }
    public void model(String id) { models.add(id); }
    public boolean hasModel(String id) { return models.contains(id); }

    public void warn(String message) { warnings.add(message); }

    Map<String, byte[]> entries() { return entries; }
    List<String> warnings() { return warnings; }
}
