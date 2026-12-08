package org.districompute.gpu.cuda.ffm;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

/**
 * Bindings to the parts of the CUDA driver API the backend uses. Only symbols that have been stable across CUDA
 * 11, 12 and 13 are used (the {@code _v2} entry points and the primary context), so one build works with every
 * driver from CUDA 11 on. {@code size_t} is 64-bit on every platform CUDA supports.
 */
final class CudaDriver {

    static final int CUDA_SUCCESS = 0;
    static final int ATTRIBUTE_MULTIPROCESSOR_COUNT = 16;
    static final int ATTRIBUTE_COMPUTE_CAPABILITY_MAJOR = 75;
    static final int ATTRIBUTE_COMPUTE_CAPABILITY_MINOR = 76;

    private final MethodHandle cuInit;
    private final MethodHandle cuDriverGetVersion;
    private final MethodHandle cuDeviceGetCount;
    private final MethodHandle cuDeviceGet;
    private final MethodHandle cuDeviceGetName;
    private final MethodHandle cuDeviceTotalMem;
    private final MethodHandle cuDeviceGetAttribute;
    private final MethodHandle cuDevicePrimaryCtxRetain;
    private final MethodHandle cuCtxSetCurrent;
    private final MethodHandle cuCtxSynchronize;
    private final MethodHandle cuModuleLoadData;
    private final MethodHandle cuModuleUnload;
    private final MethodHandle cuModuleGetFunction;
    private final MethodHandle cuMemGetInfo;
    private final MethodHandle cuMemAlloc;
    private final MethodHandle cuMemFree;
    private final MethodHandle cuMemcpyHtoD;
    private final MethodHandle cuMemcpyDtoH;
    private final MethodHandle cuMemsetD8;
    private final MethodHandle cuLaunchKernel;
    private final MethodHandle cuGetErrorName;

    CudaDriver(SymbolLookup library) {
        Linker linker = Linker.nativeLinker();
        Binder b = new Binder(linker, library);
        cuInit = b.bind("cuInit", JAVA_INT);
        cuDriverGetVersion = b.bind("cuDriverGetVersion", ADDRESS);
        cuDeviceGetCount = b.bind("cuDeviceGetCount", ADDRESS);
        cuDeviceGet = b.bind("cuDeviceGet", ADDRESS, JAVA_INT);
        cuDeviceGetName = b.bind("cuDeviceGetName", ADDRESS, JAVA_INT, JAVA_INT);
        cuDeviceTotalMem = b.bind("cuDeviceTotalMem_v2", ADDRESS, JAVA_INT);
        cuDeviceGetAttribute = b.bind("cuDeviceGetAttribute", ADDRESS, JAVA_INT, JAVA_INT);
        cuDevicePrimaryCtxRetain = b.bind("cuDevicePrimaryCtxRetain", ADDRESS, JAVA_INT);
        cuCtxSetCurrent = b.bind("cuCtxSetCurrent", ADDRESS);
        cuCtxSynchronize = b.bind("cuCtxSynchronize");
        cuModuleLoadData = b.bind("cuModuleLoadData", ADDRESS, ADDRESS);
        cuModuleUnload = b.bind("cuModuleUnload", ADDRESS);
        cuModuleGetFunction = b.bind("cuModuleGetFunction", ADDRESS, ADDRESS, ADDRESS);
        cuMemGetInfo = b.bind("cuMemGetInfo_v2", ADDRESS, ADDRESS);
        cuMemAlloc = b.bind("cuMemAlloc_v2", ADDRESS, JAVA_LONG);
        cuMemFree = b.bind("cuMemFree_v2", JAVA_LONG);
        cuMemcpyHtoD = b.bind("cuMemcpyHtoD_v2", JAVA_LONG, ADDRESS, JAVA_LONG);
        cuMemcpyDtoH = b.bind("cuMemcpyDtoH_v2", ADDRESS, JAVA_LONG, JAVA_LONG);
        cuMemsetD8 = b.bind("cuMemsetD8_v2", JAVA_LONG, JAVA_BYTE, JAVA_LONG);
        cuLaunchKernel = b.bind("cuLaunchKernel", ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT,
                JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, ADDRESS);
        cuGetErrorName = b.bind("cuGetErrorName", JAVA_INT, ADDRESS);
    }

    void init() {
        check("cuInit", call(cuInit, 0));
    }

    /** The driver's CUDA version, for example 12040 for 12.4. */
    int driverVersion() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(JAVA_INT);
            check("cuDriverGetVersion", call(cuDriverGetVersion, out));
            return out.get(JAVA_INT, 0);
        }
    }

    int deviceCount() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(JAVA_INT);
            check("cuDeviceGetCount", call(cuDeviceGetCount, out));
            return out.get(JAVA_INT, 0);
        }
    }

    int device(int ordinal) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(JAVA_INT);
            check("cuDeviceGet", call(cuDeviceGet, out, ordinal));
            return out.get(JAVA_INT, 0);
        }
    }

    String deviceName(int device) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(256);
            check("cuDeviceGetName", call(cuDeviceGetName, out, 256, device));
            return out.getString(0);
        }
    }

    long totalMemory(int device) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(JAVA_LONG);
            check("cuDeviceTotalMem_v2", call(cuDeviceTotalMem, out, device));
            return out.get(JAVA_LONG, 0);
        }
    }

    int attribute(int device, int attribute) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(JAVA_INT);
            check("cuDeviceGetAttribute", call(cuDeviceGetAttribute, out, attribute, device));
            return out.get(JAVA_INT, 0);
        }
    }

    /** Retains the device's primary context, the one the CUDA runtime would use too. */
    MemorySegment retainPrimaryContext(int device) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(ADDRESS);
            check("cuDevicePrimaryCtxRetain", call(cuDevicePrimaryCtxRetain, out, device));
            return out.get(ADDRESS, 0);
        }
    }

    /** Makes a context current on the calling thread; required before any other call on that thread. */
    void setCurrent(MemorySegment context) {
        check("cuCtxSetCurrent", call(cuCtxSetCurrent, context));
    }

    void synchronize() {
        check("cuCtxSynchronize", call(cuCtxSynchronize));
    }

    /** Loads a module from a cubin or a NUL-terminated PTX image. */
    MemorySegment loadModule(MemorySegment image) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(ADDRESS);
            check("cuModuleLoadData", call(cuModuleLoadData, out, image));
            return out.get(ADDRESS, 0);
        }
    }

    void unloadModule(MemorySegment module) {
        call(cuModuleUnload, module);
    }

    MemorySegment function(MemorySegment module, String name) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(ADDRESS);
            check("cuModuleGetFunction(" + name + ")", call(cuModuleGetFunction, out, module,
                    arena.allocateFrom(name)));
            return out.get(ADDRESS, 0);
        }
    }

    /** Free device memory in bytes. */
    long freeMemory() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment free = arena.allocate(JAVA_LONG);
            MemorySegment total = arena.allocate(JAVA_LONG);
            check("cuMemGetInfo_v2", call(cuMemGetInfo, free, total));
            return free.get(JAVA_LONG, 0);
        }
    }

    /** Allocates device memory; returns the device pointer. */
    long malloc(long bytes) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(JAVA_LONG);
            check("cuMemAlloc_v2(" + bytes + " bytes)", call(cuMemAlloc, out, Math.max(1, bytes)));
            return out.get(JAVA_LONG, 0);
        }
    }

    /** Frees device memory; errors are ignored because this runs in cleanup paths. */
    void free(long pointer) {
        if (pointer != 0) {
            call(cuMemFree, pointer);
        }
    }

    void copyToDevice(long device, MemorySegment host, long bytes) {
        check("cuMemcpyHtoD_v2", call(cuMemcpyHtoD, device, host, bytes));
    }

    void copyToHost(MemorySegment host, long device, long bytes) {
        check("cuMemcpyDtoH_v2", call(cuMemcpyDtoH, host, device, bytes));
    }

    void zero(long device, long bytes) {
        check("cuMemsetD8_v2", call(cuMemsetD8, device, (byte) 0, bytes));
    }

    /**
     * Launches a kernel on the default stream.
     *
     * @param function the kernel
     * @param grid grid size (x, y)
     * @param block block size (x, y)
     * @param args the kernel's arguments: {@link Integer} for {@code int}, {@link Long} for {@code long long} and
     *     device pointers, {@link Double} for {@code double}
     */
    void launch(MemorySegment function, int[] grid, int[] block, Object... args) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment params = arena.allocate(ADDRESS, args.length);
            for (int i = 0; i < args.length; i++) {
                MemorySegment slot;
                if (args[i] instanceof Integer v) {
                    slot = arena.allocate(JAVA_INT);
                    slot.set(JAVA_INT, 0, v);
                } else if (args[i] instanceof Long v) {
                    slot = arena.allocate(JAVA_LONG);
                    slot.set(JAVA_LONG, 0, v);
                } else if (args[i] instanceof Double v) {
                    slot = arena.allocate(JAVA_DOUBLE);
                    slot.set(JAVA_DOUBLE, 0, v);
                } else {
                    throw new IllegalArgumentException("Unsupported kernel argument " + args[i]);
                }
                params.setAtIndex(ADDRESS, i, slot);
            }
            check("cuLaunchKernel", call(cuLaunchKernel, function, grid[0], grid[1], 1, block[0], block[1], 1, 0,
                    MemorySegment.NULL, params, MemorySegment.NULL));
        }
    }

    private void check(String what, int result) {
        if (result != CUDA_SUCCESS) {
            throw new CudaException(what, result, errorName(result));
        }
    }

    private String errorName(int result) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(ADDRESS);
            if (call(cuGetErrorName, result, out) != CUDA_SUCCESS) {
                return "CUDA error";
            }
            MemorySegment text = out.get(ADDRESS, 0);
            return text.equals(MemorySegment.NULL) ? "CUDA error" : text.reinterpret(256).getString(0);
        }
    }

    static int call(MethodHandle handle, Object... args) {
        try {
            return (int) handle.invokeWithArguments(args);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new CudaException("native call failed", e);
        }
    }

    /** Creates downcall handles that return a C {@code int} (CUresult or nvrtcResult). */
    static final class Binder {
        private final Linker linker;
        private final SymbolLookup library;

        Binder(Linker linker, SymbolLookup library) {
            this.linker = linker;
            this.library = library;
        }

        MethodHandle bind(String name, java.lang.foreign.MemoryLayout... arguments) {
            MemorySegment symbol = library.find(name).orElseThrow(() ->
                    new IllegalStateException("symbol " + name + " not found"));
            return linker.downcallHandle(symbol, FunctionDescriptor.of(JAVA_INT, arguments));
        }

        java.util.Optional<MethodHandle> bindOptional(String name, java.lang.foreign.MemoryLayout... arguments) {
            return library.find(name).map(symbol -> linker.downcallHandle(symbol,
                    FunctionDescriptor.of(JAVA_INT, arguments)));
        }

        MethodHandle bindReturningAddress(String name, java.lang.foreign.MemoryLayout... arguments) {
            MemorySegment symbol = library.find(name).orElseThrow(() ->
                    new IllegalStateException("symbol " + name + " not found"));
            return linker.downcallHandle(symbol, FunctionDescriptor.of(ADDRESS, arguments));
        }
    }
}
