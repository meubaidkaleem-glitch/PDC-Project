package org.districompute.app.study;

import java.util.Locale;

/** Number formatting for the findings of studies. */
final class Numbers {

    private Numbers() {
    }

    /**
     * A number without needless digits: whole numbers with thousands separators, others with two significant
     * decimals at most.
     *
     * @param value the number
     * @return its text
     */
    static String compact(double value) {
        if (!Double.isFinite(value)) {
            return String.valueOf(value);
        }
        if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            return String.format(Locale.ROOT, "%,d", (long) value);
        }
        double abs = Math.abs(value);
        if (abs >= 100) {
            return String.format(Locale.ROOT, "%,.0f", value);
        }
        if (abs >= 10) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }

    /**
     * A duration.
     *
     * @param millis milliseconds
     * @return for example {@code 0.42 ms}, {@code 12.3 ms} or {@code 1.24 s}
     */
    static String millis(double millis) {
        if (millis >= 1000) {
            return String.format(Locale.ROOT, "%.2f s", millis / 1000);
        }
        return compact(millis >= 100 ? Math.rint(millis) : millis) + " ms";
    }

    /**
     * An amount of memory.
     *
     * @param bytes bytes
     * @return for example {@code 512 B}, {@code 3.2 KiB} or {@code 1.50 MiB}
     */
    static String bytes(double bytes) {
        String[] units = {"B", "KiB", "MiB", "GiB", "TiB"};
        int unit = 0;
        double value = bytes;
        while (Math.abs(value) >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return (unit == 0 ? compact(Math.rint(value)) : compact(value)) + " " + units[unit];
    }
}
