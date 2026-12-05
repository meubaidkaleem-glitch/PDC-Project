package org.districompute.app.task;

import java.util.Optional;
import org.districompute.core.algorithm.AlgorithmCategory;
import org.districompute.core.algorithm.AlgorithmDescriptor;
import org.districompute.core.algorithm.ParameterSpec;
import org.districompute.core.algorithm.ParameterType;

/**
 * Which parameters accept an uploaded picture. The rule follows Core's image algorithms rather than naming them: an
 * algorithm in Core's {@code IMAGE_PROCESSING} category whose integer-array parameter {@code pixels} holds
 * {@code 0xRRGGBB} values row by row, with integer parameters {@code width} and {@code height} giving its size. An
 * uploaded picture fills {@code pixels} and sets {@code width} and {@code height} to its own size.
 */
public final class ImageInputs {

    /** The parameter an uploaded picture fills. */
    public static final String PIXELS = "pixels";
    /** The parameter set to the picture's width. */
    public static final String WIDTH = "width";
    /** The parameter set to the picture's height. */
    public static final String HEIGHT = "height";

    private ImageInputs() {
    }

    /**
     * Limits of a picture upload for a parameter.
     *
     * @param maxWidth largest width Core accepts
     * @param maxHeight largest height Core accepts
     * @param maxPixels largest number of pixels Core accepts in the parameter
     */
    public record Limits(int maxWidth, int maxHeight, int maxPixels) {
    }

    /**
     * The limits of a picture upload, if the parameter accepts one.
     *
     * @param descriptor the algorithm
     * @param parameter the parameter
     * @return the limits, or empty if the parameter does not take pictures
     */
    public static Optional<Limits> limits(AlgorithmDescriptor descriptor, String parameter) {
        if (descriptor.category() != AlgorithmCategory.IMAGE_PROCESSING || !PIXELS.equals(parameter)) {
            return Optional.empty();
        }
        Optional<ParameterSpec> pixels = find(descriptor, PIXELS, ParameterType.INTEGER_ARRAY);
        Optional<ParameterSpec> width = find(descriptor, WIDTH, ParameterType.INTEGER);
        Optional<ParameterSpec> height = find(descriptor, HEIGHT, ParameterType.INTEGER);
        if (pixels.isEmpty() || width.isEmpty() || height.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Limits(bound(width.get()), bound(height.get()),
                pixels.get().maxLength() == null ? Integer.MAX_VALUE : pixels.get().maxLength()));
    }

    private static Optional<ParameterSpec> find(AlgorithmDescriptor descriptor, String name, ParameterType type) {
        return descriptor.parameters().stream().filter(p -> p.name().equals(name) && p.type() == type).findFirst();
    }

    private static int bound(ParameterSpec spec) {
        Number maximum = spec.maximum();
        return maximum == null || maximum.doubleValue() >= Integer.MAX_VALUE ? Integer.MAX_VALUE
                : maximum.intValue();
    }
}
