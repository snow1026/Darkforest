package io.github.lumpq.darkforest.auth;

import java.util.UUID;

/** info/users/<userName>.json 에 저장되는 등록 정보 */
public record AuthUser(
        String uuid,
        String minecraftName,
        String userName,
        String discordId,
        String discordName,
        String previousNickname,
        String registeredAt,
        String registeredBy
) {
    public AuthUser {
        discordId = discordId == null ? "" : discordId;
        discordName = discordName == null ? "" : discordName;
    }

    public UUID uniqueId() {
        return UUID.fromString(uuid);
    }

    public AuthUser withMinecraftName(String name) {
        return new AuthUser(uuid, name, userName, discordId, discordName, previousNickname, registeredAt, registeredBy);
    }
}
