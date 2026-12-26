package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.rune.RuneGrade;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 내부의 등급과 공개 API의 등급이 같은 순서와 이름을 가짐 */
class RuneViewTest {
    @Test
    void gradesMatchTheApi() {
        assertEquals(Arrays.stream(RuneBook.Grade.values()).map(RuneBook.Grade::key).toList(), Arrays.stream(RuneGrade.values()).map(RuneGrade::key).toList());
    }
}
