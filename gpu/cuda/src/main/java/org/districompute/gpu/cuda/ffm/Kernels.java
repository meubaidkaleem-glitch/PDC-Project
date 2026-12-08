package org.districompute.gpu.cuda.ffm;

/**
 * CUDA C++ source of the kernels, compiled at start-up by NVRTC for the GPU that is present.
 *
 * <p>Every kernel performs exactly the IEEE-754 double operations of the corresponding Java code in Core, in the same
 * order. {@code __dmul_rn}, {@code __dadd_rn}, {@code __dsub_rn} and {@code __ddiv_rn} round to nearest and are
 * never contracted into fused multiply-adds, and the source is also compiled with {@code --fmad=false}. GPU results
 * are therefore bitwise identical to sequential CPU results, which Core verifies on the CPU after every GPU run.
 */
final class Kernels {

    static final String MATMUL = "dc_matmul";
    static final String MATADD = "dc_matadd";
    static final String MANDELBROT = "dc_mandelbrot";
    static final String MONTE_CARLO = "dc_monte_carlo";

    /** Edge of the square tiles of the matrix product, and its thread block. */
    static final int TILE = 16;
    /** Threads per block of the one-dimensional kernels (a power of two, for the reduction). */
    static final int THREADS = 256;

    static final String SOURCE = """
            #define TILE 16
            #define THREADS 256

            // C[row][col] for rows [rowStart, rowEnd): the products A[row][p] * B[p][col] are added in ascending p,
            // starting from 0.0, exactly like Core's MatrixKernels.multiplyAdd (which starts from a zero C).
            extern "C" __global__ void dc_matmul(const double* __restrict__ a, const double* __restrict__ b,
                    double* __restrict__ c, int k, int n, int rowStart, int rowEnd) {
                __shared__ double as[TILE][TILE];
                __shared__ double bs[TILE][TILE];
                const int tx = threadIdx.x;
                const int ty = threadIdx.y;
                const int col = blockIdx.x * TILE + tx;
                const int row = rowStart + blockIdx.y * TILE + ty;
                double acc = 0.0;
                for (int t = 0; t < k; t += TILE) {
                    as[ty][tx] = (row < rowEnd && t + tx < k) ? a[(long long) row * k + t + tx] : 0.0;
                    bs[ty][tx] = (t + ty < k && col < n) ? b[(long long) (t + ty) * n + col] : 0.0;
                    __syncthreads();
                    const int limit = min(TILE, k - t);
                    for (int q = 0; q < limit; ++q) {
                        acc = __dadd_rn(acc, __dmul_rn(as[ty][q], bs[q][tx]));
                    }
                    __syncthreads();
                }
                if (row < rowEnd && col < n) {
                    c[(long long) row * n + col] = acc;
                }
            }

            // c[i] = a[i] + b[i], like MatrixKernels.add.
            extern "C" __global__ void dc_matadd(const double* __restrict__ a, const double* __restrict__ b,
                    double* __restrict__ c, long long count) {
                const long long stride = (long long) blockDim.x * gridDim.x;
                for (long long i = (long long) blockIdx.x * blockDim.x + threadIdx.x; i < count; i += stride) {
                    c[i] = __dadd_rn(a[i], b[i]);
                }
            }

            // One pixel of MandelbrotView.pixel(x, y), for rows [rowStart, rowEnd).
            extern "C" __global__ void dc_mandelbrot(int* __restrict__ out, int width, int height, double centerX,
                    double centerY, double viewWidth, int maxIterations, int rowStart, int rowEnd) {
                const int x = blockIdx.x * blockDim.x + threadIdx.x;
                const int y = rowStart + blockIdx.y * blockDim.y + threadIdx.y;
                if (x >= width || y >= rowEnd) {
                    return;
                }
                const double step = __ddiv_rn(viewWidth, (double) width);
                const double cr = __dadd_rn(centerX, __dmul_rn(__dsub_rn(__dadd_rn((double) x, 0.5),
                        __ddiv_rn((double) width, 2.0)), step));
                const double ci = __dsub_rn(centerY, __dmul_rn(__dsub_rn(__dadd_rn((double) y, 0.5),
                        __ddiv_rn((double) height, 2.0)), step));
                double zr = 0.0;
                double zi = 0.0;
                int n = 0;
                while (n < maxIterations) {
                    const double zr2 = __dmul_rn(zr, zr);
                    const double zi2 = __dmul_rn(zi, zi);
                    if (__dadd_rn(zr2, zi2) > 4.0) {
                        break;
                    }
                    zi = __dadd_rn(__dmul_rn(__dmul_rn(2.0, zr), zi), ci);
                    zr = __dadd_rn(__dsub_rn(zr2, zi2), cr);
                    ++n;
                }
                int pixel = 0;
                if (n < maxIterations) {
                    const double t = __ddiv_rn((double) n, (double) maxIterations);
                    const double u = __dsub_rn(1.0, t);
                    int r = (int) __dmul_rn(__dmul_rn(__dmul_rn(__dmul_rn(__dmul_rn(9.0, u), t), t), t), 255.0);
                    int g = (int) __dmul_rn(__dmul_rn(__dmul_rn(__dmul_rn(__dmul_rn(15.0, u), u), t), t), 255.0);
                    int b = (int) __dmul_rn(__dmul_rn(__dmul_rn(__dmul_rn(__dmul_rn(8.5, u), u), u), t), 255.0);
                    r = max(0, min(255, r));
                    g = max(0, min(255, g));
                    b = max(0, min(255, b));
                    pixel = (r << 16) | (g << 8) | b;
                }
                out[(long long) y * width + x] = pixel;
            }

            // CounterRandom.longAt: SplitMix64 of a counter. Java's signed long arithmetic wraps exactly like
            // unsigned 64-bit arithmetic, and >>> is the unsigned shift.
            __device__ __forceinline__ unsigned long long dc_mix(unsigned long long seed, unsigned long long stream,
                    unsigned long long index) {
                unsigned long long z = seed + (index + 1ULL) * 0x9E3779B97F4A7C15ULL + stream * 0xD1B54A32D192ED03ULL;
                z = (z ^ (z >> 30)) * 0xBF58476D1CE4E5B9ULL;
                z = (z ^ (z >> 27)) * 0x94D049BB133111EBULL;
                return z ^ (z >> 31);
            }

            // CounterRandom.unitAt: the top 53 bits times 2^-53 (0x3CA0000000000000).
            __device__ __forceinline__ double dc_unit(unsigned long long seed, unsigned long long stream,
                    unsigned long long index) {
                return __dmul_rn(__ull2double_rn(dc_mix(seed, stream, index) >> 11),
                        __longlong_as_double(0x3CA0000000000000LL));
            }

            // Hits of samples [first, end) of MonteCarloPiAlgorithm, summed into *hits.
            extern "C" __global__ void dc_monte_carlo(unsigned long long seed, long long first, long long end,
                    unsigned long long* hits) {
                __shared__ unsigned long long partial[THREADS];
                unsigned long long count = 0;
                const long long stride = (long long) blockDim.x * gridDim.x;
                for (long long i = first + (long long) blockIdx.x * blockDim.x + threadIdx.x; i < end; i += stride) {
                    const double x = dc_unit(seed, 1ULL, (unsigned long long) i);
                    const double y = dc_unit(seed, 2ULL, (unsigned long long) i);
                    if (__dadd_rn(__dmul_rn(x, x), __dmul_rn(y, y)) < 1.0) {
                        ++count;
                    }
                }
                partial[threadIdx.x] = count;
                __syncthreads();
                for (int s = blockDim.x / 2; s > 0; s >>= 1) {
                    if (threadIdx.x < s) {
                        partial[threadIdx.x] += partial[threadIdx.x + s];
                    }
                    __syncthreads();
                }
                if (threadIdx.x == 0) {
                    atomicAdd(hits, partial[0]);
                }
            }
            """;

    private Kernels() {
    }
}
