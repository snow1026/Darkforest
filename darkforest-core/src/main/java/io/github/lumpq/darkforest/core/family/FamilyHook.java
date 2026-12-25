package io.github.lumpq.darkforest.core.family;

/** 가문이 사라질 때 파일런처럼 가문에 묶인 데이터를 함께 정리합니다. 호출하는 스레드는 정해져 있지 않습니다. */
public interface FamilyHook {
    void merged(FamilyData kept, FamilyData absorbed);
    void removed(FamilyData family);
}
