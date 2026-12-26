package io.github.lumpq.darkforest.rune;

/**
 * 속성과 등급이 정해진 룬 하나입니다.
 *
 * @param element 속성 ID. {@code runes.yml}의 {@code elements} 아래 이름
 * @param grade 등급
 */
public record Rune(String element, RuneGrade grade) {
    /** @return {@code 속성:등급} 형식의 ID. 예) {@code flame:legendary} */
    public String id() { return element + ":" + grade.key(); }
}
