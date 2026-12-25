package io.github.lumpq.darkforest.core.avatar;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AvatarListenerTest {
    @Test
    void hurtYawUsesDirectionRelativeToMannequinFacing() {
        assertEquals(0, AvatarHurtAnimation.yaw(0, 0, 0, 0, 1));
        assertEquals(90, AvatarHurtAnimation.yaw(0, 0, 0, -1, 0));
        assertEquals(180, AvatarHurtAnimation.yaw(0, 0, 0, 0, -1));
        assertEquals(270, AvatarHurtAnimation.yaw(0, 0, 0, 1, 0));
    }

    @Test
    void hurtYawAccountsForMannequinFacing() {
        assertEquals(0, AvatarHurtAnimation.yaw(0, 0, 90, -1, 0));
    }

    @Test
    void hurtYawDefaultsToFrontWhenSourceOverlapsMannequin() {
        assertEquals(0, AvatarHurtAnimation.yaw(0, 0, 0, 0, 0));
    }

}