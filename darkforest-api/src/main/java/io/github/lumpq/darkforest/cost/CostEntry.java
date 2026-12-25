package io.github.lumpq.darkforest.cost;

/**
 * 설정에서 읽은 비용 한 항목입니다.
 *
 * <p>여러 비용을 함께 받을 때 하나라도 실패하면 이미 받은 비용의 {@link #refund}가 100%로 호출됩니다.
 * 되돌릴 수 있는 비용이라면 반드시 구현하세요.
 */
public interface CostEntry {
    /** @return 비용 종류 ID */
    String type();

    /** @return 비용 이름(MiniMessage) */
    String displayName();

    /** @return 표시할 필요량 */
    String amountText();

    /** @return 필요량 뒤에 붙는 단위. 없으면 빈 문자열 */
    default String unitText() { return ""; }

    /**
     * 비용을 낼 수 있는지 확인합니다. 화면을 그릴 때도 호출되므로 빠르게 반환해야 합니다.
     *
     * @param context 비용 정보
     * @return 낼 수 있으면 {@code true}
     */
    boolean has(CostContext context);

    /**
     * 현재 보유량을 표시할 문자열로 반환합니다.
     *
     * @param context 비용 정보
     * @return 보유량
     */
    String haveText(CostContext context);

    /**
     * 비용을 받습니다.
     *
     * @param context 비용 정보
     * @return 전부 받았으면 {@code true}. {@code false}면 아무것도 받지 않은 상태여야 함
     */
    boolean take(CostContext context);

    /**
     * 받은 비용을 되돌립니다. 기본 구현은 아무것도 하지 않습니다.
     *
     * @param context 비용 정보
     * @param percent 되돌릴 비율(0~100)
     */
    default void refund(CostContext context, double percent) {}
}
