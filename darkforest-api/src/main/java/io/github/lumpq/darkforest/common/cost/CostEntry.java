package io.github.lumpq.darkforest.common.cost;

/** A parsed cost that can be checked, charged, and refunded. */
public interface CostEntry {
    String type();

    String displayName();

    String amountText();

    default String unitText() { return ""; }

    boolean has(CostContext context);

    String haveText(CostContext context);

    boolean take(CostContext context);

    default void refund(CostContext context, double percent) {}
}
