package io.github.lumpq.darkforest.force.api;

/** Public chance values for one enhancement attempt. Values are percentages. */
public record ForceChance(double success, double down, double destroy, double downOnFail, double destroyOnFail) {
    public static final ForceChance ALWAYS = new ForceChance(100, 0, 0, 0, 0);

    public double fail() { return Math.max(0, 100 - success - down - destroy); }
}
