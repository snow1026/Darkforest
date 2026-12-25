package io.github.lumpq.darkforest.core.platform;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Bukkit 공통 아이템 저장 형식입니다. Spigot이 저장한 데이터를 Paper로 옮겨도 읽을 수 있습니다. */
public final class ItemStreams {
    private ItemStreams() {}

    /** Java 직렬화 머리글로 시작하는지 */
    public static boolean matches(byte[] bytes) {
        return bytes.length > 2 && bytes[0] == (byte) 0xAC && bytes[1] == (byte) 0xED;
    }

    public static byte[] write(ItemStack item) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (BukkitObjectOutputStream out = new BukkitObjectOutputStream(bytes)) {
            out.writeObject(item);
        } catch (IOException e) {
            throw new IllegalStateException("아이템을 저장하지 못했습니다: " + item.getType(), e);
        }
        return bytes.toByteArray();
    }

    public static ItemStack read(byte[] bytes) throws IOException, ClassNotFoundException {
        try (BukkitObjectInputStream in = new BukkitObjectInputStream(new ByteArrayInputStream(bytes))) {
            return (ItemStack) in.readObject();
        }
    }
}
