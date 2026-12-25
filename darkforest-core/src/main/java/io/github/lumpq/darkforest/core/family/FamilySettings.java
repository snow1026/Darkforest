package io.github.lumpq.darkforest.core.family;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

public record FamilySettings(
        boolean enabled,
        int maxMembers,
        String defaultPrefix,
        String defaultDescription,
        int defaultMaxMembers,
        String displayFormat,
        boolean requireMembership,
        boolean separateNether,
        boolean followLeaderSkin,
        boolean discordEnabled,
        String discordCategoryFormat,
        String discordTextChannelFormat,
        String discordVoiceChannelFormat,
        String discordJoinMessage,
        boolean bypassOps,
        boolean applyDisplayName,
        boolean mergeIgnoresLimit
) {
    public static FamilySettings from(FileConfiguration config) {
        int defaultMaxMembers = config.getInt("family.default-max-members", -1);
        if (defaultMaxMembers < -1) defaultMaxMembers = -1;
        return new FamilySettings(
                config.getBoolean("family.enabled", true),
                Math.max(0, config.getInt("family.max-members", 4)),
                string(config, "family.default-prefix", "가문"),
                string(config, "family.default-description", ""),
                defaultMaxMembers,
                string(config, "family.display-format", "<gray>[ <prefix> ]</gray> <name>"),
                config.getBoolean("family.require-membership", true),
                config.getBoolean("family.nether.enabled", true),
                config.getBoolean("family.skin.follow-leader", true),
                config.getBoolean("family.discord.enabled", true),
                string(config, "family.discord.category-name", "{family}"),
                string(config, "family.discord.text-channel-name", "{family}"),
                string(config, "family.discord.voice-channel-name", "{family}"),
                string(config, "family.discord.member-joined-message", "{username}님이 {family} 가문에 참여했습니다."),
                config.getBoolean("family.bypass-ops", false),
                config.getBoolean("family.apply-display-name", true),
                config.getBoolean("family.merge.ignore-max-members", true)
        );
    }

    FamilyData newFamily(String familyName, String leader) {
        return new FamilyData(familyName, leader, List.of(), defaultPrefix, defaultDescription, defaultMaxMembers);
    }

    int effectiveMaxMembers(FamilyData family) {
        return family.maxMembers() >= 0 ? family.maxMembers() : maxMembers;
    }

    private static String string(FileConfiguration config, String path, String fallback) {
        String value = config.getString(path, fallback);
        return value == null ? fallback : value;
    }
}