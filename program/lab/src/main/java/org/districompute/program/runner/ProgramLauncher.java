package org.districompute.program.runner;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/**
 * Runs a user program in a separate, short-lived JVM: the program's classes and the runner on the class path, a
 * memory cap, a time limit, a throwaway working directory and an emptied environment, and for "serial" runs pinned
 * to one CPU core (Windows {@code start /affinity 1}, Linux {@code taskset -c 0}) with the JVM told it has one
 * processor. Its standard output and error are captured (up to {@link #MAX_OUTPUT} characters each).
 */
public final class ProgramLauncher {

    /** Characters of standard output or error kept per run. */
    public static final int MAX_OUTPUT = 1 << 20;

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
            .startsWith("windows");

    private ProgramLauncher() {
    }

    /**
     * A run.
     *
     * @param bundle the program
     * @param mode runner mode
     * @param args the mode's arguments after the entry class
     * @param stdin standard input, or {@code null}
     * @param heapMb maximum heap of the child JVM
     * @param timeoutSeconds time limit
     * @param pinned run on one CPU core
     * @param jvmOptions extra JVM options (for example a garbage collector)
     * @param files files to write into the working directory before the run (name to content)
     */
    public record Request(ProgramBundle bundle, String mode, List<String> args, String stdin, int heapMb,
            int timeoutSeconds, boolean pinned, List<String> jvmOptions, Map<String, byte[]> files) {
    }

    /**
     * What happened.
     *
     * @param exitCode the child's exit code (-1 if it was killed)
     * @param timedOut whether the time limit killed it
     * @param cancelled whether a cancellation killed it
     * @param stdout captured standard output
     * @param stderr captured standard error
     * @param reply the runner's reply (empty if it never wrote one)
     * @param wallNanos time from start to exit of the child process, JVM start-up included
     * @param pinned whether the run was really pinned to one core
     * @param outputFiles files the child wrote that were asked for, by name
     */
    public record Result(int exitCode, boolean timedOut, boolean cancelled, String stdout, String stderr,
            Properties reply, long wallNanos, boolean pinned, Map<String, byte[]> outputFiles) {

        /**
         * Whether the runner finished its request.
         *
         * @return {@code true} for status ok
         */
        public boolean ok() {
            return "ok".equals(reply.getProperty("status")) && !timedOut && !cancelled;
        }

        /**
         * Time the user code took, measured inside the child.
         *
         * @return nanoseconds, or -1
         */
        public long programNanos() {
            return Long.parseLong(reply.getProperty("nanos", "-1"));
        }

        /**
         * A one-line reason for a failure.
         *
         * @return the reason
         */
        public String failure() {
            if (timedOut) {
                return "the time limit was reached";
            }
            if (cancelled) {
                return "the run was cancelled";
            }
            String error = reply.getProperty("error");
            if (error != null) {
                return error;
            }
            String tail = stderr.length() > 600 ? stderr.substring(stderr.length() - 600) : stderr;
            return "the JVM exited with code " + exitCode + (tail.isBlank() ? "" : ": " + tail.strip());
        }
    }

    /**
     * Whether "serial" runs can be pinned to one core on this machine.
     *
     * @return {@code true} on Windows and on Linux with {@code taskset}
     */
    public static boolean canPin() {
        return WINDOWS || taskset() != null;
    }

    private static String taskset() {
        for (String candidate : List.of("/usr/bin/taskset", "/bin/taskset")) {
            if (Files.isExecutable(Path.of(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Runs a request, checking the bytecode first.
     *
     * @param request the run
     * @param cancelled polled every 50 ms; when it returns {@code true} the child is killed
     * @param keep names of files in the working directory to return
     * @return the outcome
     */
    public static Result run(Request request, BooleanSupplier cancelled, List<String> keep) {
        List<String> problems = BytecodeChecker.check(request.bundle());
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("The program uses things programs may not use: "
                    + String.join("; ", problems));
        }
        Path work = null;
        try {
            work = Files.createTempDirectory("districompute-program");
            Path classes = work.resolve("classes");
            request.bundle().writeTo(classes);
            for (Map.Entry<String, byte[]> f : request.files().entrySet()) {
                Files.write(work.resolve(f.getKey()), f.getValue());
            }
            Path stdin = work.resolve("stdin.txt");
            Files.writeString(stdin, request.stdin() == null ? "" : request.stdin(), StandardCharsets.UTF_8);
            Path reply = work.resolve("reply.properties");

            List<String> jvm = new ArrayList<>();
            jvm.add(ProcessHandle.current().info().command().orElse(Path.of(System.getProperty("java.home"), "bin",
                    WINDOWS ? "java.exe" : "java").toString()));
            jvm.add("-Xmx" + Math.max(32, request.heapMb()) + "m");
            jvm.add("-Xss4m");
            jvm.add("-XX:+DisableAttachMechanism");
            jvm.add("-XX:-UsePerfData");
            jvm.add("-Dfile.encoding=UTF-8");
            jvm.add("-Dstdout.encoding=UTF-8");
            jvm.add("-Djava.io.tmpdir=" + work);
            if (request.pinned()) {
                jvm.add("-XX:ActiveProcessorCount=1");
            }
            jvm.addAll(request.jvmOptions());
            jvm.add("-cp");
            jvm.add(RunnerClasspath.path() + File.pathSeparator + classes);
            jvm.add(RunnerMain.class.getName());
            jvm.add(request.mode());
            jvm.add(reply.toString());
            jvm.add(request.bundle().entryClass());
            jvm.addAll(request.args());

            List<String> command = new ArrayList<>();
            boolean pinned = false;
            if (request.pinned() && WINDOWS) {
                command.addAll(List.of("cmd.exe", "/c", "start", "\"\"", "/b", "/wait", "/affinity", "1"));
                pinned = true;
            } else if (request.pinned() && taskset() != null) {
                command.addAll(List.of(taskset(), "-c", "0"));
                pinned = true;
            }
            command.addAll(jvm);

            ProcessBuilder builder = new ProcessBuilder(command).directory(work.toFile())
                    .redirectInput(stdin.toFile())
                    .redirectOutput(work.resolve("stdout.txt").toFile())
                    .redirectError(work.resolve("stderr.txt").toFile());
            Map<String, String> env = builder.environment();
            String systemRoot = env.get("SystemRoot");
            String path = env.get(WINDOWS ? "Path" : "PATH");
            env.clear();
            if (systemRoot != null) {
                env.put("SystemRoot", systemRoot);
            }
            if (path != null) {
                env.put(WINDOWS ? "Path" : "PATH", path);
            }

            long start = System.nanoTime();
            long deadline = start + Math.max(1, request.timeoutSeconds()) * 1_000_000_000L;
            Process process = builder.start();
            boolean timedOut = false;
            boolean wasCancelled = false;
            while (process.isAlive()) {
                if (System.nanoTime() > deadline) {
                    timedOut = true;
                    break;
                }
                if (cancelled.getAsBoolean()) {
                    wasCancelled = true;
                    break;
                }
                try {
                    process.waitFor(50, java.util.concurrent.TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    wasCancelled = true;
                    break;
                }
            }
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                try {
                    process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            long wall = System.nanoTime() - start;
            Properties props = new Properties();
            if (Files.exists(reply)) {
                try (InputStream in = Files.newInputStream(reply)) {
                    props.load(in);
                }
            }
            Map<String, byte[]> outputs = new java.util.LinkedHashMap<>();
            for (String name : keep) {
                Path file = work.resolve(name);
                if (Files.exists(file)) {
                    outputs.put(name, Files.readAllBytes(file));
                }
            }
            return new Result(process.isAlive() ? -1 : exitValue(process), timedOut, wasCancelled,
                    read(work.resolve("stdout.txt")), read(work.resolve("stderr.txt")), props, wall, pinned, outputs);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not run the program: " + e.getMessage(), e);
        } finally {
            delete(work);
        }
    }

    private static int exitValue(Process process) {
        try {
            return process.exitValue();
        } catch (IllegalThreadStateException e) {
            return -1;
        }
    }

    private static String read(Path file) throws IOException {
        if (!Files.exists(file)) {
            return "";
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] bytes = in.readNBytes(MAX_OUTPUT * 4);
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (text.length() > MAX_OUTPUT) {
                return text.substring(0, MAX_OUTPUT) + "\n[output truncated after " + MAX_OUTPUT + " characters]";
            }
            return in.read() >= 0 ? text + "\n[output truncated]" : text;
        }
    }

    private static void delete(Path dir) {
        if (dir == null) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException | UncheckedIOException e) {
            // Best effort: the temporary directory is removed by the system later.
        }
    }
}
