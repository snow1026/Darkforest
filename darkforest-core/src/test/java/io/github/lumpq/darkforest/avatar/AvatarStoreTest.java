package io.github.lumpq.darkforest.avatar;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AvatarStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void persistsSkinProfileForMannequinRestore() {
        AvatarStore store = new AvatarStore(tempDir.toFile(), Logger.getLogger("AvatarStoreTest"));
        AvatarData avatar = new AvatarData();
        avatar.uuid = UUID.randomUUID().toString();
        avatar.name = "Player";
        avatar.profileName = "Player";
        avatar.skinUrl = "https://textures.minecraft.net/texture/example";
        avatar.skinModel = "SLIM";
        avatar.capeUrl = "https://textures.minecraft.net/texture/cape";

        assertTrue(store.save(avatar));

        AvatarData loaded = store.loadAll().getFirst();
        assertEquals(avatar.skinUrl, loaded.skinUrl);
        assertEquals(avatar.skinModel, loaded.skinModel);
        assertEquals(avatar.capeUrl, loaded.capeUrl);
    }
}