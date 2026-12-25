package io.github.lumpq.darkforest.core.platform;

import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.net.MalformedURLException;
import java.net.URI;

/**
 * 플레이어 스킨입니다.
 *
 * @param model CLASSIC 또는 SLIM
 * @param cape 망토 주소. 없으면 {@code null}
 * @param signed Mojang 서명이 붙은 원본. 클라이언트는 다른 플레이어의 스킨에 서명을 요구하므로 플레이어에게 입힐 때 필요함.
 *               파일에서 읽은 스킨이면 {@code null}이며 마네킹에만 사용할 수 있음
 */
public record Skin(String url, String model, String cape, PlayerTextures signed) {
    public Skin(String url, String model, String cape) {
        this(url, model, cape, null);
    }

    /** @return 프로필의 스킨. 스킨이 없으면 {@code null} */
    public static Skin of(PlayerProfile profile) {
        if (profile == null || profile.getTextures().getSkin() == null) return null;
        PlayerTextures textures = profile.getTextures();
        return new Skin(textures.getSkin().toExternalForm(), textures.getSkinModel().name(),
                textures.getCape() == null ? null : textures.getCape().toExternalForm(), textures);
    }

    public void applyTo(PlayerProfile profile) {
        if (signed != null) {
            profile.setTextures(signed);
            return;
        }
        PlayerTextures textures = profile.getTextures();
        try {
            textures.setSkin(URI.create(url).toURL(), "SLIM".equals(model) ? PlayerTextures.SkinModel.SLIM : PlayerTextures.SkinModel.CLASSIC);
            if (cape != null && !cape.isBlank()) textures.setCape(URI.create(cape).toURL());
        } catch (MalformedURLException | IllegalArgumentException e) {
            throw new IllegalArgumentException("스킨 주소가 올바르지 않습니다: " + url, e);
        }
        profile.setTextures(textures);
    }
}
