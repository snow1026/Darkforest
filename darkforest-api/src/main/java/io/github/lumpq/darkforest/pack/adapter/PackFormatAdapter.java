package io.github.lumpq.darkforest.pack.adapter;

import io.github.lumpq.darkforest.adapter.VersionedAdapter;

public interface PackFormatAdapter extends VersionedAdapter {
    record Format(int major, Integer minor) {
        public Format {
            if (major < 1 || (minor != null && minor < 0)) {
                throw new IllegalArgumentException("Invalid resource-pack format");
            }
        }

        public static Format fromNumber(double value) {
            if (!Double.isFinite(value) || value < 1) throw new IllegalArgumentException("Invalid resource-pack format");
            int major = (int) value;
            double fractional = value - major;
            if (fractional == 0) return new Format(major, null);
            int minor = (int) Math.round(fractional * 10);
            if (minor < 1 || minor > 9 || Math.abs(fractional - minor / 10.0) > 1e-8) {
                throw new IllegalArgumentException("Unsupported resource-pack format minor version: " + value);
            }
            return new Format(major, minor);
        }
    }

    Format minimumSupportedPackFormat();
    Format maximumSupportedPackFormat();
    boolean modernMetadata();
}
