package io.github.lumpq.darkforest.platform.folia;

import io.github.lumpq.darkforest.platform.paper.PaperBridge;

/** Folia 구현입니다. API는 Paper와 같고 실행 중에 월드를 만들 수 없습니다. 작업 예약의 차이는 SnowLib이 처리합니다. */
public final class FoliaBridge extends PaperBridge {
    @Override public String name() { return "folia"; }
    @Override public boolean canCreateWorlds() { return false; }
}
