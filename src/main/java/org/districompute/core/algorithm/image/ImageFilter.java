package org.districompute.core.algorithm.image;

/**
 * The filters of {@code image.filter}. All use integer arithmetic, so every thread and worker produces identical
 * pixels. Pixels outside the image are replaced by the nearest edge pixel (clamp to edge).
 */
public enum ImageFilter {
    /** Luminance {@code (77R + 150G + 29B) / 256}, rounded, in all three channels. */
    GRAYSCALE(1, false) {
        @Override
        int apply(Source source, int x, int y, int radius) {
            int l = luminance(source.get(x, y));
            return RgbImage.rgb(l, l, l);
        }
    },
    /** Each channel {@code c} becomes {@code 255 − c}. */
    INVERT(2, false) {
        @Override
        int apply(Source source, int x, int y, int radius) {
            return source.get(x, y) ^ RgbImage.MAX_PIXEL;
        }
    },
    /** The usual sepia tone matrix, in thousandths, truncated and clamped. */
    SEPIA(3, false) {
        @Override
        int apply(Source source, int x, int y, int radius) {
            int p = source.get(x, y);
            int r = RgbImage.red(p);
            int g = RgbImage.green(p);
            int b = RgbImage.blue(p);
            return RgbImage.rgb((393 * r + 769 * g + 189 * b) / 1000, (349 * r + 686 * g + 168 * b) / 1000,
                    (272 * r + 534 * g + 131 * b) / 1000);
        }
    },
    /** Mean of the {@code (2·radius + 1)²} neighbourhood, rounded. */
    BOX_BLUR(4, true) {
        @Override
        int apply(Source source, int x, int y, int radius) {
            int r = 0;
            int g = 0;
            int b = 0;
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    int p = source.get(x + dx, y + dy);
                    r += RgbImage.red(p);
                    g += RgbImage.green(p);
                    b += RgbImage.blue(p);
                }
            }
            int count = (2 * radius + 1) * (2 * radius + 1);
            return RgbImage.rgb((r + count / 2) / count, (g + count / 2) / count, (b + count / 2) / count);
        }
    },
    /** 5 × 5 binomial kernel {@code [1 4 6 4 1]ᵀ[1 4 6 4 1] / 256}, rounded. */
    GAUSSIAN_BLUR(5, false) {
        @Override
        int apply(Source source, int x, int y, int radius) {
            int r = 0;
            int g = 0;
            int b = 0;
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    int weight = BINOMIAL[dy + 2] * BINOMIAL[dx + 2];
                    int p = source.get(x + dx, y + dy);
                    r += weight * RgbImage.red(p);
                    g += weight * RgbImage.green(p);
                    b += weight * RgbImage.blue(p);
                }
            }
            return RgbImage.rgb((r + 128) >> 8, (g + 128) >> 8, (b + 128) >> 8);
        }

        @Override
        int halo(int radius) {
            return 2;
        }
    },
    /** 3 × 3 kernel {@code [0 −1 0; −1 5 −1; 0 −1 0]}, clamped. */
    SHARPEN(6, false) {
        @Override
        int apply(Source source, int x, int y, int radius) {
            return convolve3(source, x, y, SHARPEN_KERNEL);
        }

        @Override
        int halo(int radius) {
            return 1;
        }
    },
    /** Sobel gradient magnitude of the luminance, {@code (|Gx| + |Gy|) / 4} clamped, in all three channels. */
    EDGE_DETECT(7, false) {
        @Override
        int apply(Source source, int x, int y, int radius) {
            int l00 = luminance(source.get(x - 1, y - 1));
            int l10 = luminance(source.get(x, y - 1));
            int l20 = luminance(source.get(x + 1, y - 1));
            int l01 = luminance(source.get(x - 1, y));
            int l21 = luminance(source.get(x + 1, y));
            int l02 = luminance(source.get(x - 1, y + 1));
            int l12 = luminance(source.get(x, y + 1));
            int l22 = luminance(source.get(x + 1, y + 1));
            int gx = l20 + 2 * l21 + l22 - l00 - 2 * l01 - l02;
            int gy = l02 + 2 * l12 + l22 - l00 - 2 * l10 - l20;
            int m = (Math.abs(gx) + Math.abs(gy)) / 4;
            return RgbImage.rgb(m, m, m);
        }

        @Override
        int halo(int radius) {
            return 1;
        }
    },
    /** 3 × 3 kernel {@code [−2 −1 0; −1 1 1; 0 1 2]}, clamped. */
    EMBOSS(8, false) {
        @Override
        int apply(Source source, int x, int y, int radius) {
            return convolve3(source, x, y, EMBOSS_KERNEL);
        }

        @Override
        int halo(int radius) {
            return 1;
        }
    };

    private static final int[] BINOMIAL = {1, 4, 6, 4, 1};
    private static final int[] SHARPEN_KERNEL = {0, -1, 0, -1, 5, -1, 0, -1, 0};
    private static final int[] EMBOSS_KERNEL = {-2, -1, 0, -1, 1, 1, 0, 1, 2};

    private final int code;
    private final boolean usesRadius;

    ImageFilter(int code, boolean usesRadius) {
        this.code = code;
        this.usesRadius = usesRadius;
    }

    /**
     * Stable numeric code used in binary work units.
     *
     * @return the code
     */
    public int code() {
        return code;
    }

    /**
     * Whether the filter reads the {@code radius} parameter.
     *
     * @return {@code true} for the box blur
     */
    public boolean usesRadius() {
        return usesRadius;
    }

    /**
     * The filter with a code.
     *
     * @param code a value of {@link #code()}
     * @return the filter
     * @throws IllegalArgumentException for an unknown code
     */
    public static ImageFilter ofCode(int code) {
        for (ImageFilter filter : values()) {
            if (filter.code == code) {
                return filter;
            }
        }
        throw new IllegalArgumentException("Unknown filter code " + code);
    }

    /**
     * Rows of neighbours needed above and below an output row.
     *
     * @param radius the {@code radius} parameter
     * @return 0 for point filters
     */
    int halo(int radius) {
        return usesRadius ? radius : 0;
    }

    /**
     * Computes one output pixel.
     *
     * @param source the input, with at least {@link #halo(int)} rows around {@code y} where they exist
     * @param x column
     * @param y row
     * @param radius the {@code radius} parameter
     * @return {@code 0xRRGGBB}
     */
    abstract int apply(Source source, int x, int y, int radius);

    private static int luminance(int pixel) {
        return (77 * RgbImage.red(pixel) + 150 * RgbImage.green(pixel) + 29 * RgbImage.blue(pixel) + 128) >> 8;
    }

    private static int convolve3(Source source, int x, int y, int[] kernel) {
        int r = 0;
        int g = 0;
        int b = 0;
        int k = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int weight = kernel[k++];
                if (weight != 0) {
                    int p = source.get(x + dx, y + dy);
                    r += weight * RgbImage.red(p);
                    g += weight * RgbImage.green(p);
                    b += weight * RgbImage.blue(p);
                }
            }
        }
        return RgbImage.rgb(r, g, b);
    }

    /**
     * A band of input rows {@code [firstRow, firstRow + pixels.length / width)} of an image of height
     * {@code imageHeight}. Reads outside the image are clamped to its edge.
     *
     * @param pixels the band's pixels
     * @param width image width
     * @param firstRow image row of the band's first row
     * @param imageHeight height of the whole image
     */
    public record Source(int[] pixels, int width, int firstRow, int imageHeight) {

        /**
         * Reads a pixel, clamping the coordinates to the image.
         *
         * @param x column, may be outside the image
         * @param y row, may be outside the image but its clamped row must lie in the band
         * @return {@code 0xRRGGBB}
         */
        public int get(int x, int y) {
            int cx = Math.max(0, Math.min(width - 1, x));
            int cy = Math.max(0, Math.min(imageHeight - 1, y));
            return pixels[(cy - firstRow) * width + cx];
        }
    }
}
