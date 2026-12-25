package io.github.lumpq.darkforest.core.pack;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * 변환기: pack/<폴더>/ 안의 원본 파일들을 리소스팩 구조(assets/...)로 바꿔 줍니다.
 * Pack.registerType 으로 등록하고, pack.yml 의 types 에서 "폴더: 변환기id" 로 연결하면 새 종류를 만들 수 있습니다.
 */
public interface PackType {
    /** 변환기 id (pack.yml types 의 값) */
    String id();

    /**
     * 폴더 하나의 파일들을 팩에 추가합니다.
     * @param folder pack/ 아래 폴더 이름 (예: ui)
     * @param files  그 폴더 안의 파일 목록 (rel = 확장자를 뺀 상대 경로, 예: ui/classic)
     */
    void build(BuildContext ctx, String folder, List<SourceFile> files) throws IOException;

    record SourceFile(Path path, String rel, String ext) {
        /** 확장자를 포함한 상대 경로 */
        public String fileName() { return ext.isEmpty() ? rel : rel + "." + ext; }
    }
}
