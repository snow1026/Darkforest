package io.github.lumpq.darkforest.core.pack;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 글리프(리소스팩 글꼴 문자) 코드포인트 배정 기록 (pack/registry.yml).
 * 한 번 배정된 코드포인트는 파일을 지우거나 이름을 바꿔도 다시 쓰지 않아 서버/팩 사이에서 문자가 어긋나지 않습니다.
 */
public final class GlyphRegistry {

    /** key = "<폴더>/<경로>" (예: ui/enhance/classic). advance = 글리프가 차지하는 가로 픽셀 */
    public record Glyph(String key, int codepoint, int advance, int width, int height, int ascent) {
        public String text() { return new String(Character.toChars(codepoint)); }
    }

    /** 글꼴의 공백(space) 문자가 쓰는 영역 시작. 이 값 이상은 배정하지 않음 */
    private static final int LIMIT = 0xF800;

    private final File file;
    private final int start;
    private final Map<String, Glyph> glyphs = new LinkedHashMap<>();
    private final Map<String, Integer> codepoints = new LinkedHashMap<>();
    private int next;

    public GlyphRegistry(File file, int start) {
        this.file = file;
        this.start = start;
        this.next = start;
    }

    public void load() {
        glyphs.clear();
        codepoints.clear();
        next = start;
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        next = Math.max(start, y.getInt("next", start));

        ConfigurationSection cps = y.getConfigurationSection("codepoints");
        if (cps != null) {
            for (String enc : cps.getKeys(false)) {
                int cp = cps.getInt(enc);
                codepoints.put(decode(enc), cp);
                next = Math.max(next, cp + 1);
            }
        }
        ConfigurationSection gs = y.getConfigurationSection("glyphs");
        if (gs != null) {
            for (String enc : gs.getKeys(false)) {
                ConfigurationSection e = gs.getConfigurationSection(enc);
                if (e == null) continue;
                String key = decode(enc);
                glyphs.put(key, new Glyph(key, e.getInt("codepoint"), e.getInt("advance"),
                        e.getInt("width"), e.getInt("height"), e.getInt("ascent")));
            }
        }
    }

    public void save() throws IOException {
        YamlConfiguration y = new YamlConfiguration();

        y.set("next", next);

        for (Map.Entry<String, Integer> en : codepoints.entrySet()) {
            y.set("codepoints." + encode(en.getKey()), en.getValue());
        }

        for (Glyph g : glyphs.values()) {
            String p = "glyphs." + encode(g.key());

            y.set(p + ".codepoint", g.codepoint());
            y.set(p + ".advance", g.advance());
            y.set(p + ".width", g.width());
            y.set(p + ".height", g.height());
            y.set(p + ".ascent", g.ascent());
        }

        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("디렉터리 생성 실패: " + parent);
        }

        y.save(file);
    }

    /** 빌드를 시작할 때 현재 글리프 목록만 비움 (코드포인트 배정 기록은 유지) */
    public void beginBuild() { glyphs.clear(); }

    public int allocate(String key) {
        Integer cp = codepoints.get(key);
        if (cp != null) return cp;
        if (next >= LIMIT) throw new IllegalStateException("글리프 코드포인트가 부족합니다. pack.yml 의 glyph-start 를 낮추세요.");
        codepoints.put(key, next);
        return next++;
    }

    public void put(Glyph g) { glyphs.put(g.key(), g); }

    public Glyph get(String key) { return glyphs.get(key); }

    public Collection<Glyph> all() { return Collections.unmodifiableCollection(glyphs.values()); }

    // yml 경로 구분자('.')와 겹치지 않도록 키의 점을 바꿔 저장
    private static String encode(String key) { return key.replace('.', '|'); }
    private static String decode(String key) { return key.replace('|', '.'); }
}
