package io.github.lumpq.darkforest.force.cost;

/** costs.yml 의 비용 항목 하나. ForceCostType#parse 가 만들어 반환합니다. */
public interface CostEntry {
    /** 비용 종류 id (예: item, exp-level) */
    String type();

    /** 표시 이름 (MiniMessage 문자열 가능). costs.yml 항목에 name 이 있으면 그 값이 우선 */
    String displayName();

    /** 필요량 표시 (예: "3") */
    String amountText();

    /** 필요량 뒤에 붙는 단위 (예: "개", "레벨"). costs.yml 항목에 unit 이 있으면 그 값이 우선 */
    default String unitText() { return ""; }

    /** 지불 가능한가 */
    boolean has(CostContext ctx);

    /** 현재 보유량 표시 */
    String haveText(CostContext ctx);

    /** 실제 차감. 실패하면 false (이미 차감한 항목은 호출자가 되돌림) */
    boolean take(CostContext ctx);

    /** 결과에 따른 환급: percent 는 0~100 */
    default void refund(CostContext ctx, double percent) { }
}
