package io.github.lumpq.darkforest.core.pack;

import com.google.gson.JsonObject;

/**
 * 글꼴 위치 이동용 "공백" 문자. 1·2·4…1024 픽셀짜리 음수/양수 공백을 조합해 임의의 가로 이동을 만듭니다.
 * (글리프를 인벤토리 제목 위의 원하는 위치에 그리기 위한 기본 도구)
 */
public final class SpaceFont {
    public static final int NEG_BASE = 0xF800;
    public static final int POS_BASE = 0xF810;
    private static final int[] POW = {1, 2, 4, 8, 16, 32, 64, 128, 256, 512, 1024};

    private SpaceFont() {}

    /** px 만큼 오른쪽(+)/왼쪽(-)으로 이동시키는 문자열 */
    public static String shift(int px) {
        if (px == 0) return "";
        int base = px < 0 ? NEG_BASE : POS_BASE;
        int n = Math.abs(px);
        StringBuilder sb = new StringBuilder();
        for (int i = POW.length - 1; i >= 0; i--) {
            while (n >= POW[i]) {
                sb.append((char) (base + i));
                n -= POW[i];
            }
        }
        return sb.toString();
    }

    /** 글꼴 json 의 space provider */
    public static JsonObject provider() {
        JsonObject advances = new JsonObject();
        for (int i = 0; i < POW.length; i++) {
            advances.addProperty(String.valueOf((char) (NEG_BASE + i)), -POW[i]);
            advances.addProperty(String.valueOf((char) (POS_BASE + i)), POW[i]);
        }
        JsonObject provider = new JsonObject();
        provider.addProperty("type", "space");
        provider.add("advances", advances);
        return provider;
    }
}
