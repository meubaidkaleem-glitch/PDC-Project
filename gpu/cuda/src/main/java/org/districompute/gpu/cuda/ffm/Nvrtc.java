package org.districompute.gpu.cuda.ffm;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.util.List;
import java.util.Optional;

/** Bindings to NVRTC, the CUDA runtime compiler, which turns the kernels' CUDA C++ into a cubin or PTX image. */
final class Nvrtc {

    private final String source;
    private final MethodHandle nvrtcVersion;
    private final MethodHandle nvrtcCreateProgram;
    private final MethodHandle nvrtcCompileProgram;
    private final MethodHandle nvrtcDestroyProgram;
    private final MethodHandle nvrtcGetProgramLogSize;
    private final MethodHandle nvrtcGetProgramLog;
    private final MethodHandle nvrtcGetPTXSize;
    private final MethodHandle nvrtcGetPTX;
    private final Optional<MethodHandle> nvrtcGetCUBINSize;
    private final Optional<MethodHandle> nvrtcGetCUBIN;
    private final MethodHandle nvrtcGetErrorString;

    Nvrtc(SymbolLookup library, String source) {
        this.source = source;
        CudaDriver.Binder b = new CudaDriver.Binder(Linker.nativeLinker(), library);
        nvrtcVersion = b.bind("nvrtcVersion", ADDRESS, ADDRESS);
        nvrtcCreateProgram = b.bind("nvrtcCreateProgram", ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS);
        nvrtcCompileProgram = b.bind("nvrtcCompileProgram", ADDRESS, JAVA_INT, ADDRESS);
        nvrtcDestroyProgram = b.bind("nvrtcDestroyProgram", ADDRESS);
        nvrtcGetProgramLogSize = b.bind("nvrtcGetProgramLogSize", ADDRESS, ADDRESS);
        nvrtcGetProgramLog = b.bind("nvrtcGetProgramLog", ADDRESS, ADDRESS);
        nvrtcGetPTXSize = b.bind("nvrtcGetPTXSize", ADDRESS, ADDRESS);
        nvrtcGetPTX = b.bind("nvrtcGetPTX", ADDRESS, ADDRESS);
        // Since CUDA 11.1; older NVRTC only produces PTX.
        nvrtcGetCUBINSize = b.bindOptional("nvrtcGetCUBINSize", ADDRESS, ADDRESS);
        nvrtcGetCUBIN = b.bindOptional("nvrtcGetCUBIN", ADDRESS, ADDRESS);
        nvrtcGetErrorString = b.bindReturningAddress("nvrtcGetErrorString", JAVA_INT);
    }

    /** NVRTC's version, for example {@code "12.2"}. */
    String version() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment major = arena.allocate(JAVA_INT);
            MemorySegment minor = arena.allocate(JAVA_INT);
            check("nvrtcVersion", CudaDriver.call(nvrtcVersion, major, minor));
            return major.get(JAVA_INT, 0) + "." + minor.get(JAVA_INT, 0);
        }
    }

    boolean canProduceCubin() {
        return nvrtcGetCUBINSize.isPresent() && nvrtcGetCUBIN.isPresent();
    }

    /**
     * Compiles the source.
     *
     * @param architecture {@code sm_XY} for a cubin (machine code for exactly that GPU) or {@code compute_XY} for
     *     PTX (compiled by the driver when loaded)
     * @param arena where the image is allocated
     * @return the image: a cubin, or NUL-terminated PTX
     * @throws CudaException with the compiler log if compilation fails
     */
    MemorySegment compile(String architecture, Arena arena) {
        boolean cubin = architecture.startsWith("sm_");
        try (Arena local = Arena.ofConfined()) {
            MemorySegment programOut = local.allocate(ADDRESS);
            check("nvrtcCreateProgram", CudaDriver.call(nvrtcCreateProgram, programOut, local.allocateFrom(source),
                    local.allocateFrom("districompute_kernels.cu"), 0, MemorySegment.NULL, MemorySegment.NULL));
            MemorySegment program = programOut.get(ADDRESS, 0);
            try {
                // --fmad=false: never contract a*b+c into a fused multiply-add, so every operation rounds exactly as
                // Java's do. The kernels also use explicit __dmul_rn/__dadd_rn, which are never contracted.
                List<String> options = List.of("--gpu-architecture=" + architecture, "--fmad=false",
                        "--prec-div=true", "--prec-sqrt=true", "-default-device");
                MemorySegment optionArray = local.allocate(ADDRESS, options.size());
                for (int i = 0; i < options.size(); i++) {
                    optionArray.setAtIndex(ADDRESS, i, local.allocateFrom(options.get(i)));
                }
                int result = CudaDriver.call(nvrtcCompileProgram, program, options.size(), optionArray);
                if (result != 0) {
                    throw new CudaException("nvrtcCompileProgram(" + architecture + ")", result,
                            errorString(result) + "; log: " + log(program, local).strip());
                }
                MemorySegment size = local.allocate(JAVA_LONG);
                MemorySegment image;
                if (cubin) {
                    check("nvrtcGetCUBINSize", CudaDriver.call(nvrtcGetCUBINSize.orElseThrow(), program, size));
                    image = arena.allocate(size.get(JAVA_LONG, 0), 16);
                    check("nvrtcGetCUBIN", CudaDriver.call(nvrtcGetCUBIN.orElseThrow(), program, image));
                } else {
                    check("nvrtcGetPTXSize", CudaDriver.call(nvrtcGetPTXSize, program, size));
                    image = arena.allocate(size.get(JAVA_LONG, 0), 16);
                    check("nvrtcGetPTX", CudaDriver.call(nvrtcGetPTX, program, image));
                }
                return image;
            } finally {
                MemorySegment holder = local.allocate(ADDRESS);
                holder.set(ADDRESS, 0, program);
                CudaDriver.call(nvrtcDestroyProgram, holder);
            }
        }
    }

    private String log(MemorySegment program, Arena arena) {
        MemorySegment size = arena.allocate(JAVA_LONG);
        if (CudaDriver.call(nvrtcGetProgramLogSize, program, size) != 0) {
            return "";
        }
        long bytes = size.get(JAVA_LONG, 0);
        if (bytes <= 1) {
            return "";
        }
        MemorySegment text = arena.allocate(bytes);
        if (CudaDriver.call(nvrtcGetProgramLog, program, text) != 0) {
            return "";
        }
        String log = text.getString(0);
        return log.length() > 2000 ? log.substring(0, 2000) + "…" : log;
    }

    private void check(String what, int result) {
        if (result != 0) {
            throw new CudaException(what, result, errorString(result));
        }
    }

    private String errorString(int result) {
        try {
            MemorySegment text = (MemorySegment) nvrtcGetErrorString.invokeWithArguments(result);
            return text.equals(MemorySegment.NULL) ? "NVRTC error" : text.reinterpret(256).getString(0);
        } catch (Throwable e) {
            return "NVRTC error";
        }
    }
}
