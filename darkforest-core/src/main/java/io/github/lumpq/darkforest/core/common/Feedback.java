package io.github.lumpq.darkforest.core.common;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.util.TextUtil;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/** 사운드 / 파티클 / 메시지 설정과 재생 (랜덤 인챈트 시스템용 공용 도구) */
public final class Feedback {
    private Feedback() {}

    public record SoundCfg(Key key, float volume, float pitch) {}
    public record ParticleCfg(String name, int count, double spread, double speed) {}
    public record Msg(String chat, String actionbar, String title, String subtitle, String broadcast, int broadcastMinLevel) {}

    // ------------------------------------------------------------ 읽기
    @SuppressWarnings("PatternValidation")
    public static SoundCfg parseSound(ConfigurationSection s, Logger log, String file, String id) {
        if (s == null) return null;
        String name = s.getString("sound", "").trim();
        if (name.isEmpty() || name.equalsIgnoreCase("none")) return null;
        try {
            return new SoundCfg(Key.key(name.toLowerCase(Locale.ROOT)), (float) s.getDouble("volume", 1.0), (float) s.getDouble("pitch", 1.0));
        } catch (RuntimeException e) {
            log.warning("[" + file + "] sounds." + id + " 의 사운드 이름이 올바르지 않습니다: " + name);
            return null;
        }
    }

    public static Map<String, SoundCfg> parseSounds(ConfigurationSection ss, Logger log, String file) {
        Map<String, SoundCfg> out = new HashMap<>();
        if (ss == null) return out;
        for (String key : ss.getKeys(false)) {
            SoundCfg s = parseSound(ss.getConfigurationSection(key), log, file, key);
            out.put(key, s);   // none 도 기록 (feedback.yml 값으로 대체되지 않게)
        }
        return out;
    }

    public static Map<String, ParticleCfg> parseEffects(ConfigurationSection es) {
        Map<String, ParticleCfg> out = new HashMap<>();
        if (es == null) return out;
        for (String key : es.getKeys(false)) {
            ConfigurationSection e = es.getConfigurationSection(key);
            if (e == null) continue;
            String name = e.getString("particle", "").trim();
            if (name.isEmpty()) continue;
            out.put(key, new ParticleCfg(name.toLowerCase(Locale.ROOT), Math.max(1, e.getInt("count", 10)), e.getDouble("spread", 0.3), e.getDouble("speed", 0.0)));
        }
        return out;
    }

    public static Map<String, Msg> parseMessages(ConfigurationSection ms) {
        Map<String, Msg> out = new HashMap<>();
        if (ms == null) return out;
        for (String key : ms.getKeys(false)) {
            if (ms.isString(key)) {
                out.put(key, new Msg(nz(ms.getString(key)), null, null, null, null, 0));
                continue;
            }
            ConfigurationSection m = ms.getConfigurationSection(key);
            if (m == null) continue;
            out.put(key, new Msg(nz(m.getString("chat")), nz(m.getString("actionbar")),
                    nz(m.getString("title")), nz(m.getString("subtitle")),
                    nz(m.getString("broadcast")), m.getInt("broadcast-min-level", 0)));
        }
        return out;
    }

    private static String nz(String s) { return s == null || s.isBlank() ? null : s; }

    // ------------------------------------------------------------ 재생
    public static void send(Plugin owner, Player p, Msg m, TagResolver res, int level) {
        if (m == null) return;
        if (m.chat() != null) TextUtil.send(p, Common.mm(m.chat(), res));
        if (m.actionbar() != null) TextUtil.actionBar(p, Common.mm(m.actionbar(), res));
        if (m.title() != null || m.subtitle() != null) {
            TextUtil.showTitle(p,
                    m.title() != null ? Common.mm(m.title(), res) : Component.empty(),
                    m.subtitle() != null ? Common.mm(m.subtitle(), res) : Component.empty(), 10, 70, 20);
        }
        if (m.broadcast() != null && level >= m.broadcastMinLevel()) {
            TextUtil.broadcast(owner, Common.mm(m.broadcast(), res));
        }
    }

    public static void play(Player p, SoundCfg s) {
        if (s == null) return;
        TextUtil.playSound(p, s.key(), s.volume(), s.pitch());
    }

    /** 파티클 표시 (위치는 feedback.yml effects.origin, 잘못된 이름이면 무시) */
    public static void effect(Player p, ParticleCfg pc, Location block, CommonConfig config) {
        if (pc == null || !config.effectsEnabled()) return;
        try {
            Particle particle = DarkforestImpl.get().bridge().registries().particle(NamespacedKey.minecraft(pc.name()));
            if (particle == null) return;
            Location loc = config.effectLocation(p, block);
            p.getWorld().spawnParticle(particle, loc, pc.count(), pc.spread(), pc.spread(), pc.spread(), pc.speed());
        } catch (RuntimeException ignored) { }
    }
}
