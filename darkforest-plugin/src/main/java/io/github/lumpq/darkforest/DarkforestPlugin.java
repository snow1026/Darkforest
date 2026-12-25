package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.bootstrap.DarkforestBootstrap;
import org.bukkit.plugin.java.JavaPlugin;

/** plugin.yml 의 main 클래스입니다. 시작과 종료는 {@link DarkforestBootstrap}이 담당합니다. */
public final class DarkforestPlugin extends JavaPlugin {
    private final DarkforestBootstrap bootstrap = new DarkforestBootstrap(this);

    @Override
    public void onEnable() {
        bootstrap.enable();
    }

    @Override
    public void onDisable() {
        bootstrap.disable();
    }
}
