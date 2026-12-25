package io.github.lumpq.darkforest.core.pylon;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoordinatesTest {
    @Test
    void removesCoordinatesWithTheirPunctuation() {
        assertEquals("<green>활성화되었습니다!", Coordinates.hide("<green>활성화되었습니다! <gray>(<location>)"));
        assertEquals("설치되었습니다! <gray>(설치: <player>)", Coordinates.hide("설치되었습니다! <gray>(<location>, 설치: <player>)"));
        assertEquals("(설치: <player>)", Coordinates.hide("(설치: <player>, <location>)"));
        assertEquals("<red>파일런은 <level> <rule>에만", Coordinates.hide("<red>파일런은 y=<height> <rule>에만"));
        assertEquals("좌표 없음 (그대로) ", Coordinates.hide("좌표 없음 (그대로) "));
    }

    @Test
    void dropsLoreLines() {
        assertEquals(List.of("거리: <distance>"), Coordinates.without(List.of("좌표: <location>", "거리: <distance>"), "<location>"));
    }
}
