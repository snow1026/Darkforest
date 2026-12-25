package io.github.lumpq.darkforest.pylon;

import java.util.Locale;

/** 파일런 메뉴의 기능입니다. {@code pylon.yml}의 {@code pylon.features}에서 하나씩 켜고 끕니다. */
public enum PylonFeature {
    /** 팀원 뽑기 */
    RECRUIT,
    /** 죽은 구성원 부활 */
    REVIVE,
    /** 경험치 상점 */
    SHOP,
    /** 정찰용 겉날개 */
    SCOUT,
    /** 선물보관함. 끄면 보상을 인벤토리로 바로 지급 */
    GIFT,
    /** 파일런 창고 */
    STORAGE,
    /** 구성원 목록 */
    MEMBERS,
    /** 가문의 파일런 목록 */
    PYLONS,
    /** 침입, 파괴 등의 기록 */
    LOG,
    /** 가문이 받을 알림 선택 */
    ALERTS,
    /** 구성원을 추방하고 잃은 파일런 다시 얻기 */
    REDEEM,
    /** 파일런 강화. 다른 기능과 달리 기본으로 꺼져 있음 */
    UPGRADE;

    /**
     * 설정에서 사용하는 이름을 반환합니다.
     *
     * @return 소문자 이름
     */
    public String id() { return name().toLowerCase(Locale.ROOT); }
}
