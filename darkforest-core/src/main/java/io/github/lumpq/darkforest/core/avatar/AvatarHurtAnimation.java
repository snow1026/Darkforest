package io.github.lumpq.darkforest.core.avatar;

final class AvatarHurtAnimation {
    private AvatarHurtAnimation() {}

    static float yaw(double bodyX, double bodyZ, float bodyYaw, double sourceX, double sourceZ) {
        double dx = sourceX - bodyX;
        double dz = sourceZ - bodyZ;
        if (dx == 0 && dz == 0) return 0;

        float sourceYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float relativeYaw = (sourceYaw - bodyYaw) % 360;
        if (relativeYaw == 0) return 0;
        return relativeYaw < 0 ? relativeYaw + 360 : relativeYaw;
    }
}
