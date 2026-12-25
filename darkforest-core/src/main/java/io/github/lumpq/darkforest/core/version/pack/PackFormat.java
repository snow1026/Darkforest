package io.github.lumpq.darkforest.core.version.pack;

/** 리소스팩 형식 번호입니다. {@code minor}가 {@code null}이면 주 번호만 지정한 것입니다. */
public record PackFormat(int major, Integer minor) {
    public PackFormat {
        if (major < 1 || (minor != null && minor < 0)) {
            throw new IllegalArgumentException("Invalid resource-pack format");
        }
    }

    public static PackFormat fromNumber(double value) {
        if (!Double.isFinite(value) || value < 1) throw new IllegalArgumentException("Invalid resource-pack format");
        int major = (int) value;
        double fractional = value - major;
        if (fractional == 0) return new PackFormat(major, null);
        int minor = (int) Math.round(fractional * 10);
        if (minor < 1 || minor > 9 || Math.abs(fractional - minor / 10.0) > 1e-8) {
            throw new IllegalArgumentException("Unsupported resource-pack format minor version: " + value);
        }
        return new PackFormat(major, minor);
    }
}
