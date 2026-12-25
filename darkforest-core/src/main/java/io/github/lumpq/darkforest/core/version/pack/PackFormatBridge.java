package io.github.lumpq.darkforest.core.version.pack;

/** 서버 버전이 지원하는 리소스팩 형식 범위입니다. */
public interface PackFormatBridge {
    PackFormat minimum();

    PackFormat maximum();
}
