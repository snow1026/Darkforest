package io.github.lumpq.darkforest.common;

import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/** 이전 버전의 설정 파일 위치를 새 위치로 옮깁니다. 새 위치에 파일이 있으면 건드리지 않습니다. */
public final class LegacyFiles {
    private LegacyFiles() {}

    public static void migrate(Plugin plugin) {
        File data = plugin.getDataFolder();
        move(plugin, new File(data, "force/costs.yml"), new File(data, "costs.yml"));
        moveFolder(plugin, new File(data, "force/details/skills"), new File(data, "force/skills"));
        moveFolder(plugin, new File(data, "force/details"), new File(data, "force/attributes"));
    }

    private static void moveFolder(Plugin plugin, File from, File to) {
        File[] files = from.listFiles(File::isFile);
        if (files == null) return;
        for (File f : files) move(plugin, f, new File(to, f.getName()));
        String[] left = from.list();
        if (left != null && left.length == 0 && !from.delete()) {
            plugin.getLogger().warning("빈 폴더를 지우지 못했습니다: " + from);
        }
    }

    private static void move(Plugin plugin, File from, File to) {
        if (!from.isFile() || to.exists()) return;
        try {
            Files.createDirectories(to.getParentFile().toPath());
            Files.move(from.toPath(), to.toPath());
            plugin.getLogger().info("설정 파일 이동: " + from.getPath() + " -> " + to.getPath());
        } catch (IOException e) {
            plugin.getLogger().warning("설정 파일을 옮기지 못했습니다: " + from + " (" + e.getMessage() + ")");
        }
    }
}
