package io.github.lumpq.darkforest.core.pack.type;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lumpq.darkforest.core.pack.BuildContext;
import io.github.lumpq.darkforest.core.pack.GlyphRegistry.Glyph;
import io.github.lumpq.darkforest.core.pack.PackConfig;
import io.github.lumpq.darkforest.core.pack.PackType;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * png 한 장을 "글꼴 문자(글리프)" 하나로 바꾸는 변환기. ui(GUI 배경), icon(글자 속 아이콘) 이 이 변환기를 씁니다.
 *  옵션(pack.yml defaults.<id> 또는 assets."<폴더>/<경로>"): height(표시 높이 px, 0 = png 높이), ascent(세로 위치)
 */
public final class GlyphType implements PackType {
    private final String id;
    private final int defaultHeight;
    private final int defaultAscent;

    public GlyphType(String id, int defaultHeight, int defaultAscent) {
        this.id = id;
        this.defaultHeight = defaultHeight;
        this.defaultAscent = defaultAscent;
    }

    @Override public String id() { return id; }

    @Override
    public void build(BuildContext ctx, String folder, List<SourceFile> files) throws IOException {
        for (SourceFile f : files) {
            if (!f.ext().equals("png")) {
                ctx.warn(folder + "/" + f.fileName() + ": png 파일만 지원합니다.");
                continue;
            }
            BufferedImage img = ImageIO.read(f.path().toFile());
            if (img == null) {
                ctx.warn(folder + "/" + f.fileName() + ": 이미지를 읽을 수 없습니다.");
                continue;
            }
            PackConfig.Options o = ctx.options(id, folder, f.rel());
            int height = o.getInt("height", defaultHeight);
            if (height <= 0) height = img.getHeight();
            int ascent = Math.min(o.getInt("ascent", defaultAscent), height);

            // 바닐라 글꼴 규칙: 문자가 차지하는 폭 = (오른쪽 투명 열을 뺀 폭) x 배율 + 1
            double scale = (double) height / img.getHeight();
            int advance = (int) (0.5 + actualWidth(img) * scale) + 1;
            int width = (int) Math.round(img.getWidth() * scale);

            String key = folder + "/" + f.rel();
            int cp = ctx.glyphs().allocate(key);
            ctx.copy(ctx.assetPath("textures/" + folder + "/" + f.rel() + ".png"), f.path());
            ctx.texture(folder + "/" + f.rel());

            JsonObject provider = new JsonObject();
            provider.addProperty("type", "bitmap");
            provider.addProperty("file", ctx.ns() + ":" + folder + "/" + f.rel() + ".png");
            provider.addProperty("ascent", ascent);
            provider.addProperty("height", height);
            JsonArray chars = new JsonArray();
            chars.add(new String(Character.toChars(cp)));
            provider.add("chars", chars);
            ctx.addFontProvider(provider);

            ctx.glyphs().put(new Glyph(key, cp, advance, width, height, ascent));
        }
    }

    /** 투명하지 않은 픽셀이 있는 가장 오른쪽 열까지의 폭 */
    private static int actualWidth(BufferedImage img) {
        for (int x = img.getWidth() - 1; x >= 0; x--) {
            for (int y = 0; y < img.getHeight(); y++) {
                if ((img.getRGB(x, y) >>> 24) != 0) return x + 1;
            }
        }
        return 0;
    }
}
