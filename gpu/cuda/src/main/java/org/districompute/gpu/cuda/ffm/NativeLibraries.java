package org.districompute.gpu.cuda.ffm;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.SymbolLookup;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds the CUDA driver library and NVRTC without assuming a CUDA version. Every candidate is tried in order; the
 * first that loads is used for the driver, and every NVRTC that loads is offered to the backend (it keeps the first
 * whose output the driver accepts).
 *
 * <p>Overrides: {@code DISTRICOMPUTE_LIBCUDA} / {@code -Ddistricompute.cuda.driver} and {@code DISTRICOMPUTE_NVRTC}
 * / {@code -Ddistricompute.cuda.nvrtc}, each a full path to the library.
 */
final class NativeLibraries {

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
            .startsWith("windows");
    private static final Pattern LINUX_NVRTC = Pattern.compile("libnvrtc\\.so(\\.\\d+)*");
    private static final Pattern WINDOWS_NVRTC = Pattern.compile("nvrtc64_\\d+(_\\d+)?\\.dll");

    private NativeLibraries() {
    }

    /** A library that loaded, with where it came from. */
    record Loaded(SymbolLookup lookup, String source) {
    }

    /**
     * Loads the CUDA driver library.
     *
     * @param failures receives one line per candidate that did not load
     * @return the library, or {@code null}
     */
    static Loaded driver(List<String> failures) {
        List<String> candidates = new ArrayList<>();
        override("districompute.cuda.driver", "DISTRICOMPUTE_LIBCUDA", candidates);
        if (WINDOWS) {
            candidates.add("nvcuda.dll");
        } else {
            candidates.add("libcuda.so.1");
            candidates.add("libcuda.so");
            // Google Colab keeps the driver here; WSL and NVIDIA containers use the others.
            for (String dir : List.of("/usr/lib64-nvidia", "/usr/lib/x86_64-linux-gnu", "/usr/local/nvidia/lib64",
                    "/usr/lib/wsl/lib", "/usr/lib64")) {
                candidates.add(dir + "/libcuda.so.1");
            }
        }
        for (String candidate : candidates) {
            Loaded loaded = load(candidate, failures);
            if (loaded != null) {
                return loaded;
            }
        }
        return null;
    }

    /**
     * Loads every NVRTC library that can be found, the CUDA toolkit's first, then copies bundled with Python
     * packages (for example PyTorch's on Google Colab).
     *
     * @param failures receives one line per candidate that did not load
     * @return the libraries, in order of preference
     */
    static List<Loaded> nvrtc(List<String> failures) {
        Set<String> candidates = new LinkedHashSet<>();
        List<String> overrides = new ArrayList<>();
        override("districompute.cuda.nvrtc", "DISTRICOMPUTE_NVRTC", overrides);
        candidates.addAll(overrides);
        List<Path> dirs = new ArrayList<>();
        for (String variable : List.of("CUDA_HOME", "CUDA_PATH", "CUDA_ROOT")) {
            String home = System.getenv(variable);
            if (home != null && !home.isBlank()) {
                dirs.add(Path.of(home, WINDOWS ? "bin" : "lib64"));
                if (WINDOWS) {
                    dirs.add(Path.of(home, "bin", "x64"));
                }
            }
        }
        if (WINDOWS) {
            dirs.addAll(children(Path.of("C:/Program Files/NVIDIA GPU Computing Toolkit/CUDA"), "v*", "bin"));
            dirs.addAll(children(Path.of("C:/Program Files/NVIDIA GPU Computing Toolkit/CUDA"), "v*", "bin/x64"));
        } else {
            dirs.add(Path.of("/usr/local/cuda/lib64"));
            dirs.add(Path.of("/usr/local/cuda/targets/x86_64-linux/lib"));
            dirs.addAll(children(Path.of("/usr/local"), "cuda-*", "lib64"));
            dirs.add(Path.of("/usr/lib/x86_64-linux-gnu"));
            dirs.add(Path.of("/usr/lib64"));
            for (Path python : List.of(Path.of("/usr/local/lib"), Path.of("/usr/lib"))) {
                for (Path site : children(python, "python3*", "dist-packages")) {
                    dirs.add(site.resolve("nvidia/cuda_nvrtc/lib"));
                }
                for (Path site : children(python, "python3*", "site-packages")) {
                    dirs.add(site.resolve("nvidia/cuda_nvrtc/lib"));
                }
            }
        }
        for (Path dir : dirs) {
            candidates.addAll(matching(dir));
        }
        if (!WINDOWS) {
            candidates.add("libnvrtc.so");
            for (int major = 14; major >= 11; major--) {
                candidates.add("libnvrtc.so." + major);
            }
        }
        List<Loaded> found = new ArrayList<>();
        Set<String> seenFiles = new LinkedHashSet<>();
        for (String candidate : candidates) {
            String key = canonical(candidate);
            if (!seenFiles.add(key)) {
                continue;
            }
            Loaded loaded = load(candidate, failures);
            if (loaded != null) {
                found.add(loaded);
            }
        }
        return found;
    }

    private static void override(String property, String variable, List<String> out) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(variable);
        }
        if (value != null && !value.isBlank()) {
            out.add(value.strip());
        }
    }

    private static Loaded load(String candidate, List<String> failures) {
        try {
            boolean path = candidate.contains("/") || candidate.contains("\\");
            if (path && !Files.isRegularFile(Path.of(candidate))) {
                return null;
            }
            SymbolLookup lookup = path ? SymbolLookup.libraryLookup(Path.of(candidate), Arena.global())
                    : SymbolLookup.libraryLookup(candidate, Arena.global());
            return new Loaded(lookup, candidate);
        } catch (IllegalArgumentException | IllegalCallerException | UnsatisfiedLinkError e) {
            failures.add(candidate + ": " + e.getMessage());
            return null;
        }
    }

    /** NVRTC libraries in a directory, newest version first; the builtins library is not NVRTC itself. */
    private static List<String> matching(Path dir) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        Pattern pattern = WINDOWS ? WINDOWS_NVRTC : LINUX_NVRTC;
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path file : stream) {
                if (pattern.matcher(file.getFileName().toString()).matches()) {
                    files.add(file);
                }
            }
        } catch (IOException | SecurityException e) {
            return List.of();
        }
        files.sort(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed());
        return files.stream().map(Path::toString).toList();
    }

    private static List<Path> children(Path parent, String glob, String suffix) {
        if (!Files.isDirectory(parent)) {
            return List.of();
        }
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(parent, glob)) {
            for (Path child : stream) {
                out.add(child.resolve(suffix));
            }
        } catch (IOException | SecurityException e) {
            return List.of();
        }
        out.sort(Comparator.comparing(Path::toString).reversed());
        return out;
    }

    private static String canonical(String candidate) {
        if (!candidate.contains("/") && !candidate.contains("\\")) {
            return candidate;
        }
        try {
            return Path.of(candidate).toRealPath().toString();
        } catch (IOException | SecurityException e) {
            return candidate;
        }
    }
}
