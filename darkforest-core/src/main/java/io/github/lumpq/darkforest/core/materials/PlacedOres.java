package io.github.lumpq.darkforest.core.materials;

import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Arrays;

/** 플레이어가 놓은 광물의 위치. 다시 캐서 재료를 계속 얻지 못하도록 청크에 저장하며, 서버를 껐다 켜도 남습니다. */
final class PlacedOres {
    private final NamespacedKey key;

    PlacedOres(NamespacedKey key) {
        this.key = key;
    }

    /** 청크 안의 위치 하나를 숫자 하나로 */
    static int pack(int x, int y, int z) { return (y + 2048) << 8 | (x & 15) << 4 | z & 15; }

    static int[] with(int[] values, int value) {
        if (Arrays.stream(values).anyMatch(each -> each == value)) return values;
        int[] out = Arrays.copyOf(values, values.length + 1);
        out[values.length] = value;
        return out;
    }

    static int[] without(int[] values, int value) { return Arrays.stream(values).filter(each -> each != value).toArray(); }

    private int[] read(Chunk chunk) { return chunk.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER_ARRAY, new int[0]); }

    void add(Block block) {
        int[] before = read(block.getChunk());
        int[] after = with(before, pack(block.getX(), block.getY(), block.getZ()));
        if (after != before) block.getChunk().getPersistentDataContainer().set(key, PersistentDataType.INTEGER_ARRAY, after);
    }

    /** @return 플레이어가 놓았던 블록이면 true. 기록은 지움 */
    boolean remove(Block block) {
        int[] before = read(block.getChunk());
        int[] after = without(before, pack(block.getX(), block.getY(), block.getZ()));
        if (after.length == before.length) return false;
        PersistentDataContainer data = block.getChunk().getPersistentDataContainer();
        if (after.length == 0) data.remove(key);
        else data.set(key, PersistentDataType.INTEGER_ARRAY, after);
        return true;
    }
}
