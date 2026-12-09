package org.districompute.program;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks a method of a {@link Benchmark} as a candidate algorithm. See {@link Benchmark} for the method shapes. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Variant {

    /**
     * Name shown in the comparison.
     *
     * @return the name
     */
    String value();

    /**
     * The method takes a {@link Parallel} and uses its threads.
     *
     * @return whether it is parallel
     */
    boolean parallel() default false;

    /**
     * The method computes a slice {@code [from, to)}; {@link Benchmark#combine} merges slices.
     *
     * @return whether it is distributed
     */
    boolean distributed() default false;
}
