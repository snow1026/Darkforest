package io.github.lumpq.darkforest.core.avatar;

import io.github.lumpq.darkforest.core.util.ItemUtil;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** 접속을 종료한 플레이어 1명의 저장 상태. 아바타 엔티티는 이 데이터로 언제든 다시 만들 수 있습니다. */
public final class AvatarData {
    /** 0~35 인벤토리(플레이어 슬롯 번호), 36 헬멧, 37 흉갑, 38 레깅스, 39 부츠, 40 왼손 */
    public static final int SIZE = 41;
    public static final int HELMET = 36, CHEST = 37, LEGS = 38, BOOTS = 39, OFFHAND = 40;

    String uuid;
    String name;
    String profileName;
    String world;
    double x, y, z;
    float yaw;
    int heldSlot;
    double health = 20, maxHealth = 20;
    boolean dead;
    /** 죽은 채로 나간 경우(옵션): 보여주기만 하고 접속 시 아무것도 적용하지 않음 */
    boolean displayOnly;
    boolean leftHanded;
    String skinUrl, skinModel, capeUrl;
    /** 디스크 저장용 (Base64) */
    String[] items;

    transient ItemStack[] stacks = new ItemStack[SIZE];

    public UUID owner() {
        return UUID.fromString(uuid);
    }

    ItemStack item(int index) {
        ItemStack item = stacks[index];
        return ItemUtil.isEmpty(item) ? null : item.clone();
    }

    AvatarData copy() {
        AvatarData copy = new AvatarData();
        copy.uuid = uuid;
        copy.name = name;
        copy.profileName = profileName;
        copy.world = world;
        copy.x = x;
        copy.y = y;
        copy.z = z;
        copy.yaw = yaw;
        copy.heldSlot = heldSlot;
        copy.health = health;
        copy.maxHealth = maxHealth;
        copy.dead = dead;
        copy.displayOnly = displayOnly;
        copy.leftHanded = leftHanded;
        copy.skinUrl = skinUrl;
        copy.skinModel = skinModel;
        copy.capeUrl = capeUrl;
        copy.items = items == null ? null : items.clone();
        copy.stacks = new ItemStack[SIZE];
        for (int i = 0; i < SIZE; i++) copy.stacks[i] = ItemUtil.isEmpty(stacks[i]) ? null : stacks[i].clone();
        return copy;
    }
}
