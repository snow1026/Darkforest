package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class EffectStateTest {
    private record Skill(Plugin owner, String id) implements EnhanceSkill {
        @Override public Object parseSettings(ConfigurationSection entry) { return entry.getInt("power"); }
    }

    private static final EnhanceApi API = (EnhanceApi) Proxy.newProxyInstance(EnhanceApi.class.getClassLoader(),
            new Class<?>[]{EnhanceApi.class}, (proxy, method, args) -> switch (method.getName()) {
                case "isActive" -> true;
                case "maxLevel" -> 10;
                default -> null;
            });

    private static EffectStateImpl state(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        EffectStateImpl state = new EffectStateImpl(API, new Skill(null, "sample"));
        state.enabled(true);
        state.load(config, Logger.getAnonymousLogger());
        return state;
    }

    @Test
    void skillsStartAtTheMaximumLevelUnlessConfigured() throws Exception {
        EffectStateImpl state = state("targets:\n  sword: {power: 3}\n  axe: {level: 4, power: 7}\n");
        assertNull(state.activeForGroup("sword", 9));
        assertEquals(3, state.activeForGroup("sword", 10).settings(Integer.class));
        Active axe = state.activeForGroup("axe", 4);
        assertEquals(7, axe.settings(Integer.class));
        assertEquals(7, axe.binding().params().get("power"));
    }

    @Test
    void wildcardAppliesToGroupsWithoutTheirOwnEntry() throws Exception {
        EffectStateImpl state = state("targets:\n  '*': {level: 1, power: 1}\n  bow: {enabled: false}\n");
        assertNotNull(state.activeForGroup("sword", 1));
        assertNull(state.activeForGroup("bow", 10));
    }

    @Test
    void unregisteredOrDisabledEffectsAreInert() throws Exception {
        assertFalse(new EffectStateImpl(API, new Skill(null, "sample")).enabled());
        EffectStateImpl state = state("targets:\n  sword: {level: 1}\n");
        state.enabled(false);
        assertNull(state.activeForGroup("sword", 10));
    }
}
