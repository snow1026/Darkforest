package io.github.lumpq.darkforest.platform.paper;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.github.lumpq.darkforest.core.version.avatar.AvatarBridge;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Pose;

public final class PaperAvatarBridge implements AvatarBridge {
    @Override
    public void setProfile(Mannequin mannequin, PlayerProfile profile) {
        mannequin.setProfile(ResolvableProfile.resolvableProfile(profile));
    }

    @Override
    public void setPose(Mannequin mannequin, String pose) {
        mannequin.setPose(Pose.valueOf(pose));
    }
}
