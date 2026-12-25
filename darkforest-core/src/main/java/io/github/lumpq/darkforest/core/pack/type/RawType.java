package io.github.lumpq.darkforest.core.pack.type;

import io.github.lumpq.darkforest.core.pack.BuildContext;
import io.github.lumpq.darkforest.core.pack.PackType;

import java.io.IOException;
import java.util.List;

/**
 * 원본 그대로 복사 변환기 (pack/raw/...). 폴더 안의 구조가 곧 zip 의 구조입니다.
 *  pack/raw/assets/minecraft/lang/ko_kr.json  ->  zip 의 assets/minecraft/lang/ko_kr.json
 * 쉐이더, 언어 파일, 다른 팩의 리소스 등 위 변환기로 처리되지 않는 모든 것에 사용합니다.
 */
public final class RawType implements PackType {
    @Override public String id() { return "raw"; }

    @Override
    public void build(BuildContext ctx, String folder, List<SourceFile> files) throws IOException {
        for (SourceFile f : files) ctx.copy(f.fileName(), f.path());
    }
}
