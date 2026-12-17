package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.api.DarkforestApi;
import io.github.lumpq.darkforest.integration.DarkforestApiProvider;
import org.bukkit.plugin.ServicePriority;

public final class DarkforestBootstrap extends Darkforest {
    @Override
    public void onEnable() {
        super.onEnable();
        getServer().getServicesManager().register(DarkforestApi.class, new DarkforestApiProvider(), this, ServicePriority.Normal);
        getLogger().info("Darkforest API service registered");
    }
}
