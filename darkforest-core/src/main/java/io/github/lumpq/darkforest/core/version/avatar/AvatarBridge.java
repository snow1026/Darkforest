package io.github.lumpq.darkforest.core.version.avatar;

import com.destroystokyo.paper.profile.PlayerProfile;
import org.bukkit.entity.Mannequin;

public interface AvatarBridge {
    void setProfile(Mannequin mannequin, PlayerProfile profile);
    void setPose(Mannequin mannequin, String pose);
}
