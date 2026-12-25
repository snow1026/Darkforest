package io.github.lumpq.darkforest.core.avatar;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Pose;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AvatarSettingsTest {
    @Test
    void defaultsToSleepingPose() {
        assertEquals(Pose.SLEEPING, AvatarSettings.load(new YamlConfiguration()).pose());
    }

    @Test
    void usesConfiguredMannequinPose() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("avatar.pose", "STANDING");

        assertEquals(Pose.STANDING, AvatarSettings.load(config).pose());
    }

    @Test
    void fallsBackForUnsupportedPose() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("avatar.pose", "DYING");

        assertEquals(Pose.SLEEPING, AvatarSettings.load(config).pose());
    }
}