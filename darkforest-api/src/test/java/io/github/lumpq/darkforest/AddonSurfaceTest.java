package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.avatar.AvatarApi;
import io.github.lumpq.darkforest.cost.*;
import io.github.lumpq.darkforest.enchant.EnchantApi;
import io.github.lumpq.darkforest.end.EndApi;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.EnhanceStat;
import io.github.lumpq.darkforest.family.FamilyApi;
import io.github.lumpq.darkforest.item.ItemApi;
import io.github.lumpq.darkforest.rune.Rune;
import io.github.lumpq.darkforest.rune.RuneApi;
import io.github.lumpq.darkforest.rune.RuneEffect;
import io.github.lumpq.darkforest.rune.RuneGrade;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 애드온이 core 없이 API만으로 확장을 작성하고 서비스를 찾을 수 있는지 확인합니다. */
class AddonSurfaceTest {
    private record SampleSkill(Plugin owner, String id) implements EnhanceSkill, Listener {}
    private record SampleRune(Plugin owner, String id) implements RuneEffect, Listener {}
    private record SampleStat(Plugin owner, String id) implements EnhanceStat {}
    private record SampleCost(Plugin owner, String id) implements CostType {
        @Override public CostEntry parse(ConfigurationSection entry, CostItems items) {
            return new CostEntry() {
                @Override public String type() { return id; }
                @Override public String displayName() { return id; }
                @Override public String amountText() { return "1"; }
                @Override public boolean has(CostContext context) { return true; }
                @Override public String haveText(CostContext context) { return "1"; }
                @Override public boolean take(CostContext context) { return true; }
            };
        }
    }

    /** 컴파일되는 것만으로 등록 API의 모양을 보장 */
    @SuppressWarnings("unused")
    private static void register(Plugin addon) {
        EnhanceApi enhance = EnhanceApi.get();
        enhance.registerSkill(new SampleSkill(addon, "sample"));
        enhance.registerStat(new SampleStat(addon, "sample"));
        enhance.registerLorePlaceholder(addon, "sample", context -> "x");
        enhance.registerLoreSection(addon, "sample", (rule, level, item) -> List.of("<gray>sample"));
        RuneApi.get().registerEffect(new SampleRune(addon, "sample"));
        Darkforest.get().costs().register(new SampleCost(addon, "sample"));
    }

    @AfterEach
    void reset() { DarkforestProvider.set(null); }

    @Test
    void effectsNeedOnlyOwnerAndId() {
        EnhanceSkill skill = new SampleSkill(null, "sample");
        assertEquals("skills", skill.folder());
        assertEquals(-1, skill.defaultMinLevel());
        assertEquals("enhance/skills/sample.yml", skill.defaultResource());
        RuneEffect rune = new SampleRune(null, "sample");
        assertEquals("rune/sample.yml", rune.defaultResource());
        assertEquals(1, rune.damageMultiplier(null, null, null));
        assertEquals(1, rune.receivedMultiplier(null, null));
        assertEquals(0, rune.focusTicks(null));
        assertEquals("flame:legendary", new Rune("flame", RuneGrade.LEGENDARY).id());
        assertEquals("attributes", new SampleStat(null, "sample").folder());
    }

    @Test
    void providerReportsMissingServiceAndReturnsActiveOne() {
        assertTrue(Darkforest.find().isEmpty());
        assertThrows(IllegalStateException.class, Darkforest::get);
        Darkforest service = new Darkforest() {
            @Override public EnhanceApi enhance() { return null; }
            @Override public EnchantApi enchant() { return null; }
            @Override public CostRegistry costs() { return null; }
            @Override public ItemApi items() { return null; }
            @Override public FamilyApi families() { return null; }
            @Override public AvatarApi avatars() { return null; }
            @Override public EndApi end() { return null; }
            @Override public io.github.lumpq.darkforest.game.GameApi game() { return null; }
            @Override public io.github.lumpq.darkforest.pylon.PylonApi pylons() { return null; }
            @Override public RuneApi runes() { return null; }
            @Override public io.github.lumpq.darkforest.material.MaterialApi materials() { return null; }
        };
        DarkforestProvider.set(service);
        assertSame(service, Darkforest.get());
        assertSame(service, Darkforest.find().orElseThrow());
    }

    @Test
    void publicInterfacesDoNotLeakCore() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.github.lumpq.darkforest.core.DarkforestImpl"));
    }
}
