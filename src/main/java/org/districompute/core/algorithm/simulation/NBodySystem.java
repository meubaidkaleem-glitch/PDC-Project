package org.districompute.core.algorithm.simulation;

import org.districompute.core.algorithm.support.CounterRandom;

/**
 * A self-gravitating system of {@code n} bodies (units with G = 1), generated from a seed: positions uniform in the
 * cube [−1, 1]³, small random velocities, and masses in [0.5, 1.5)/n so that the total mass is about 1. Every node
 * regenerates the same system from {@code (bodies, seed)}, so only those travel to workers.
 *
 * <p>{@link #advance} moves a range of bodies by one symplectic-Euler step: the acceleration from every other body
 * (Plummer-softened, summed in ascending body order), then {@code v += a·dt} and {@code x += v·dt}. Each body's new
 * state depends only on the old state of all bodies, so ranges can be computed independently and give exactly the
 * values of a sequential run.
 */
public final class NBodySystem {

    /** Doubles per body in the state matrix: x, y, z, vx, vy, vz. */
    public static final int STATE = 6;

    private final int bodies;
    private final long seed;
    private final double dt;
    private final double softening;
    private final double[] x;
    private final double[] y;
    private final double[] z;
    private final double[] vx;
    private final double[] vy;
    private final double[] vz;
    private final double[] mass;

    /**
     * Generates a system.
     *
     * @param bodies number of bodies, at least 2
     * @param seed generator seed
     * @param dt time step, positive
     * @param softening Plummer softening length, positive
     */
    public NBodySystem(int bodies, long seed, double dt, double softening) {
        if (bodies < 2 || !(dt > 0) || !(softening > 0)) {
            throw new IllegalArgumentException("Need at least 2 bodies and positive dt and softening");
        }
        this.bodies = bodies;
        this.seed = seed;
        this.dt = dt;
        this.softening = softening;
        x = new double[bodies];
        y = new double[bodies];
        z = new double[bodies];
        vx = new double[bodies];
        vy = new double[bodies];
        vz = new double[bodies];
        mass = new double[bodies];
        for (int i = 0; i < bodies; i++) {
            x[i] = CounterRandom.symmetricAt(seed, 1, i);
            y[i] = CounterRandom.symmetricAt(seed, 2, i);
            z[i] = CounterRandom.symmetricAt(seed, 3, i);
            vx[i] = 0.05 * CounterRandom.symmetricAt(seed, 4, i);
            vy[i] = 0.05 * CounterRandom.symmetricAt(seed, 5, i);
            vz[i] = 0.05 * CounterRandom.symmetricAt(seed, 6, i);
            mass[i] = (0.5 + CounterRandom.unitAt(seed, 7, i)) / bodies;
        }
    }

    /**
     * Number of bodies.
     *
     * @return bodies
     */
    public int bodies() {
        return bodies;
    }

    /**
     * Generator seed.
     *
     * @return seed
     */
    public long seed() {
        return seed;
    }

    /**
     * Time step.
     *
     * @return dt
     */
    public double dt() {
        return dt;
    }

    /**
     * Softening length.
     *
     * @return softening
     */
    public double softening() {
        return softening;
    }

    /**
     * Mass of a body.
     *
     * @param body index
     * @return its mass
     */
    public double mass(int body) {
        return mass[body];
    }

    /**
     * The state of bodies {@code [from, to)} after one step, {@value #STATE} doubles per body.
     *
     * @param from first body
     * @param to body after the last
     * @param cancellation checked every 256 bodies
     * @return row-major {@code (to − from) × 6} state
     */
    public double[] advance(int from, int to, org.districompute.core.execution.CancellationToken cancellation) {
        double eps2 = softening * softening;
        double[] out = new double[(to - from) * STATE];
        for (int i = from; i < to; i++) {
            if (((i - from) & 255) == 0) {
                cancellation.throwIfCancelled();
            }
            double xi = x[i];
            double yi = y[i];
            double zi = z[i];
            double ax = 0;
            double ay = 0;
            double az = 0;
            for (int j = 0; j < bodies; j++) {
                if (j == i) {
                    continue;
                }
                double dx = x[j] - xi;
                double dy = y[j] - yi;
                double dz = z[j] - zi;
                double r2 = dx * dx + dy * dy + dz * dz + eps2;
                double s = mass[j] / (r2 * Math.sqrt(r2));
                ax += dx * s;
                ay += dy * s;
                az += dz * s;
            }
            double nvx = vx[i] + ax * dt;
            double nvy = vy[i] + ay * dt;
            double nvz = vz[i] + az * dt;
            int k = (i - from) * STATE;
            out[k] = xi + nvx * dt;
            out[k + 1] = yi + nvy * dt;
            out[k + 2] = zi + nvz * dt;
            out[k + 3] = nvx;
            out[k + 4] = nvy;
            out[k + 5] = nvz;
        }
        return out;
    }
}
