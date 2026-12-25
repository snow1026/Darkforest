package io.github.lumpq.darkforest.core.pack.type;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lumpq.darkforest.core.pack.BuildContext;
import io.github.lumpq.darkforest.core.pack.PackConfig;
import io.github.lumpq.darkforest.core.pack.PackType;

import java.io.IOException;
import java.util.List;

/**
 * 소리 변환기 (pack/sound/...). ogg 파일 하나가 사운드 이벤트 하나가 됩니다.
 *  pack/sound/enhance/success.ogg  ->  사운드 이름 "<namespace>:enhance.success"  (경로의 / 는 . 로 바뀜)
 *  옵션: volume, pitch, stream(긴 소리는 true), subtitle
 */
public final class SoundType implements PackType {
    @Override public String id() { return "sound"; }

    @Override
    public void build(BuildContext ctx, String folder, List<SourceFile> files) throws IOException {
        for (SourceFile f : files) {
            if (!f.ext().equals("ogg")) {
                ctx.warn(folder + "/" + f.fileName() + ": ogg 파일만 지원합니다.");
                continue;
            }
            ctx.copy(ctx.assetPath("sounds/" + f.rel() + ".ogg"), f.path());

            PackConfig.Options o = ctx.options(id(), folder, f.rel());
            JsonObject sound = new JsonObject();
            sound.addProperty("name", ctx.ns() + ":" + f.rel());
            sound.addProperty("volume", o.getDouble("volume", 1.0));
            sound.addProperty("pitch", o.getDouble("pitch", 1.0));
            sound.addProperty("stream", o.getBoolean("stream", false));
            JsonArray list = new JsonArray();
            list.add(sound);
            JsonObject event = new JsonObject();
            event.add("sounds", list);
            String subtitle = o.getString("subtitle", "");
            if (!subtitle.isBlank()) event.addProperty("subtitle", subtitle);
            ctx.sounds().add(f.rel().replace('/', '.'), event);
        }
    }
}
