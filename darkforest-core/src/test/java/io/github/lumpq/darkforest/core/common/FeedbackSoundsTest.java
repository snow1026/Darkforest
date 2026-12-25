package io.github.lumpq.darkforest.core.common;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/** 예전 설정 파일에 없는 소리도 JAR의 기본값으로 나는지 */
class FeedbackSoundsTest {
    private static YamlConfiguration yaml(String own) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(own);
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString("sounds:\n  select: { sound: \"ui.button.click\", volume: 0.5, pitch: 1.2 }\n  fail: { sound: \"block.anvil.land\" }\n");
        yaml.setDefaults(defaults);
        return yaml;
    }

    @Test
    void missingSoundsUseDefaults() throws Exception {
        var whole = Feedback.parseSounds(yaml("debug: false\n").getConfigurationSection("sounds"), Logger.getGlobal(), "test");
        assertEquals(new Feedback.SoundCfg("ui.button.click", 0.5f, 1.2f), whole.get("select"));
        var partly = Feedback.parseSounds(yaml("sounds:\n  fail: { sound: none }\n").getConfigurationSection("sounds"), Logger.getGlobal(), "test");
        assertEquals("ui.button.click", partly.get("select").key());
        assertTrue(partly.containsKey("fail"));
        assertNull(partly.get("fail"), "none 으로 끈 소리는 그대로 꺼짐");
    }
}
