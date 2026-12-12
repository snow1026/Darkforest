package io.github.lumpq.darkforest.pack.type;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.darkforest.pack.BuildContext;
import io.github.lumpq.darkforest.pack.PackConfig;
import io.github.lumpq.darkforest.pack.PackType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 커스텀 아이템 모델 변환기 (pack/item/...).
 *  - x.png          : 2D 아이템. 모델 json 을 자동 생성 (옵션 parent: 기본 minecraft:item/generated)
 *  - x.json         : 직접 만든 3D 모델(Blockbench 등). 같은 폴더의 png 는 텍스처로 함께 복사
 *  - x.png + x.json : json 이 모델, png 는 텍스처
 * 결과: 모든 x 에 대해 item-model "<namespace>:<경로>" 가 만들어져 아이템의 item-model 로 지정할 수 있습니다.
 */
public final class ItemModelType implements PackType {
    @Override public String id() { return "item"; }

    @Override
    public void build(BuildContext ctx, String folder, List<SourceFile> files) throws IOException {
        Map<String, SourceFile> png = new TreeMap<>();
        Map<String, SourceFile> json = new TreeMap<>();
        for (SourceFile f : files) {
            switch (f.ext()) {
                case "png" -> png.put(f.rel(), f);
                case "json" -> json.put(f.rel(), f);
                default -> ctx.warn(folder + "/" + f.fileName() + ": png(2D) 또는 json(3D 모델)만 지원합니다.");
            }
        }

        // 1) 텍스처 (모델 json 의 짧은 경로를 보정하려면 먼저 모두 등록되어 있어야 함)
        for (SourceFile f : png.values()) {
            ctx.copy(ctx.assetPath("textures/" + folder + "/" + f.rel() + ".png"), f.path());
            ctx.texture(folder + "/" + f.rel());
        }
        for (String rel : json.keySet()) ctx.model(folder + "/" + rel);
        for (String rel : png.keySet()) if (!json.containsKey(rel)) ctx.model(folder + "/" + rel);

        // 2) 모델
        for (SourceFile f : json.values()) {
            String text = Files.readString(f.path(), StandardCharsets.UTF_8);
            String out = text;
            if (ctx.config().rewriteTextures) {
                try {
                    out = ctx.toJson(rewrite(ctx, JsonParser.parseString(text).getAsJsonObject()));
                } catch (RuntimeException e) {
                    ctx.warn(folder + "/" + f.fileName() + ": json 을 해석하지 못해 원본 그대로 복사합니다. (" + e.getMessage() + ")");
                }
            }
            ctx.putText(ctx.assetPath("models/" + folder + "/" + f.rel() + ".json"), out);
        }
        for (SourceFile f : png.values()) {
            if (json.containsKey(f.rel())) continue;
            PackConfig.Options o = ctx.options(id(), folder, f.rel());
            JsonObject textures = new JsonObject();
            textures.addProperty("layer0", ctx.ns() + ":" + folder + "/" + f.rel());
            JsonObject model = new JsonObject();
            model.addProperty("parent", o.getString("parent", "minecraft:item/generated"));
            model.add("textures", textures);
            ctx.putJson(ctx.assetPath("models/" + folder + "/" + f.rel() + ".json"), model);
        }

        // 3) 아이템 정의 (item-model 이 가리키는 파일): assets/<ns>/items/<경로>.json
        for (String rel : new TreeSet<>(union(png, json))) {
            JsonObject model = new JsonObject();
            model.addProperty("type", "minecraft:model");
            model.addProperty("model", ctx.ns() + ":" + folder + "/" + rel);
            JsonObject def = new JsonObject();
            def.add("model", model);
            ctx.putJson(ctx.assetPath("items/" + rel + ".json"), def);
        }
    }

    private static List<String> union(Map<String, SourceFile> a, Map<String, SourceFile> b) {
        List<String> out = new ArrayList<>(a.keySet());
        for (String k : b.keySet()) if (!out.contains(k)) out.add(k);
        return out;
    }

    /** 모델 json 의 네임스페이스 없는 texture/parent 경로가 이 팩에 있는 에셋이면 네임스페이스를 붙여 줌 */
    private static JsonElement rewrite(BuildContext ctx, JsonObject obj) {
        if (obj.has("textures") && obj.get("textures").isJsonObject()) {
            JsonObject tex = obj.getAsJsonObject("textures");
            for (String key : new ArrayList<>(tex.keySet())) {
                JsonElement v = tex.get(key);
                if (!v.isJsonPrimitive()) continue;
                String s = v.getAsString();
                if (!s.startsWith("#") && !s.contains(":") && ctx.hasTexture(s)) tex.addProperty(key, ctx.ns() + ":" + s);
            }
        }
        if (obj.has("parent") && obj.get("parent").isJsonPrimitive()) {
            String p = obj.get("parent").getAsString();
            if (!p.contains(":") && ctx.hasModel(p)) obj.addProperty("parent", ctx.ns() + ":" + p);
        }
        return obj;
    }
}
