package org.districompute.gpu.cuda.ffm;

/** A CUDA driver or NVRTC call that returned an error. */
final class CudaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int code;

    CudaException(String call, int code, String name) {
        super(call + " failed: " + name + " (" + code + ")");
        this.code = code;
    }

    CudaException(String message, Throwable cause) {
        super(message, cause);
        this.code = -1;
    }

    /** The CUresult or nvrtcResult, or -1. */
    int code() {
        return code;
    }
}
