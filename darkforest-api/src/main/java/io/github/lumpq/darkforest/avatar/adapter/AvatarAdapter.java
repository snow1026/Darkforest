package io.github.lumpq.darkforest.avatar.adapter;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.github.lumpq.darkforest.adapter.VersionedAdapter;
import org.bukkit.entity.Mannequin;

public interface AvatarAdapter extends VersionedAdapter {
    void setProfile(Mannequin mannequin, PlayerProfile profile);
    void setPose(Mannequin mannequin, String pose);
}
