package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.Permission;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyDiscordSyncTest {
    @Test
    void generatedNamesAreStableAndDoNotCollapseDistinctFamilyNames() {
        String first = FamilyDiscordSync.familyChannelName("team-{family}", "a-b");
        String second = FamilyDiscordSync.familyChannelName("team-{family}", "a--b");

        assertNotEquals(first, second);
        assertEquals(first, FamilyDiscordSync.familyChannelName("team-{family}", "A-b"));
        assertTrue(first.length() <= 100);
    }

    @Test
    void recognizesExistingMemberPermissionsAndRevokedOverrides() {
        EnumSet<Permission> memberPermissions = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_HISTORY, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
        EnumSet<Permission> revokedPermissions = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_HISTORY, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);

        assertTrue(FamilyDiscordSync.hasFamilyMemberAccess(memberPermissions));
        memberPermissions.remove(Permission.MESSAGE_SEND);
        assertFalse(FamilyDiscordSync.hasFamilyMemberAccess(memberPermissions));
        assertTrue(FamilyDiscordSync.isFullyDenied(EnumSet.noneOf(Permission.class), revokedPermissions));
        assertFalse(FamilyDiscordSync.isFullyDenied(EnumSet.of(Permission.VIEW_CHANNEL), revokedPermissions));
    }
}