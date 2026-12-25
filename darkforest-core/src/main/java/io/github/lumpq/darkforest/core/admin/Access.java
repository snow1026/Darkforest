package io.github.lumpq.darkforest.core.admin;

/** 관리자 권한의 단계. darkforest.admin 은 셋을 모두 포함하고, GAME 과 SETTINGS 는 VIEW 를 포함합니다(plugin.yml). */
public final class Access {
    public static final String ALL = "darkforest.admin";
    /** 목록, 상태, 기록, 플레이어 정보 보기 */
    public static final String VIEW = "darkforest.admin.view";
    /** 게임 시작과 정지, 가문·파일런·사망 제한 관리, 아이템 지급, 점검 모드 */
    public static final String GAME = "darkforest.admin.game";
    /** 설정 변경과 다시 읽기, 백업 복원, 리소스팩. 설정에는 콘솔 명령어를 실행하는 항목이 있어 OP와 같은 수준 */
    public static final String SETTINGS = "darkforest.admin.settings";

    private Access() {}
}
