package io.github.lumpq.darkforest.core.version;

/** 버전 모듈의 진입점입니다. {@code META-INF/darkforest/nms-versions}에 적힌 클래스가 구현합니다. */
public interface VersionProvider {
    VersionBridge create();
}
