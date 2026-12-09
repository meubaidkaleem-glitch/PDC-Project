package org.districompute.program.runner;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.Serializable;
import java.io.StringWriter;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import org.districompute.program.Benchmark;
import org.districompute.program.Parallel;
import org.districompute.program.Variant;

/**
 * Entry point of the child JVM that runs a user program (never the application's JVM). Started by
 * {@link ProgramLauncher} as {@code RunnerMain <mode> <replyFile> …}; writes its outcome to the reply file as
 * properties, while the program's own output goes to the process's stdout and stderr.
 *
 * <p>Modes: {@code describe <class>}, {@code check <class> <n> <seed>}, {@code main <class> <args…>},
 * {@code variant <class> <name> <n> <seed> <threads> <warmUp>}, {@code slice <class> <name> <n> <seed> <from> <to>
 * <outFile>} and {@code combine <class> <n> <partFiles…>}. Times are measured around the user code only, so the
 * JVM's start-up is never part of them.
 */
public final class RunnerMain {

    private RunnerMain() {
    }

    /** A variant found on a benchmark class. */
    record Found(String name, String kind, Method method) {
    }

    /**
     * Runs one request.
     *
     * @param args mode, reply file, then the mode's arguments
     */
    public static void main(String[] args) {
        Path reply = Path.of(args[1]);
        Properties out = new Properties();
        int code = 0;
        try {
            switch (args[0]) {
                case "describe" -> describe(load(args[2]), out);
                case "check" -> check(load(args[2]), Integer.parseInt(args[3]), Long.parseLong(args[4]), out);
                case "main" -> runMain(load(args[2]), Arrays.copyOfRange(args, 3, args.length), out);
                case "variant" -> variant(load(args[2]), args[3], Integer.parseInt(args[4]), Long.parseLong(args[5]),
                        Integer.parseInt(args[6]), "1".equals(args[7]), out);
                case "slice" -> slice(load(args[2]), args[3], Integer.parseInt(args[4]), Long.parseLong(args[5]),
                        Long.parseLong(args[6]), Long.parseLong(args[7]), Path.of(args[8]), out);
                case "combine" -> combine(load(args[2]), Arrays.copyOfRange(args, 4, args.length), out);
                default -> throw new IllegalArgumentException("unknown mode " + args[0]);
            }
            out.setProperty("status", "ok");
        } catch (Throwable t) {
            Throwable cause = t instanceof InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : t;
            out.setProperty("status", "error");
            out.setProperty("error", cause.toString());
            StringWriter trace = new StringWriter();
            cause.printStackTrace(new PrintWriter(trace));
            out.setProperty("trace", trace.toString().length() > 4000 ? trace.toString().substring(0, 4000)
                    : trace.toString());
            if ("main".equals(args[0])) {
                cause.printStackTrace();
            }
            code = 1;
        }
        System.out.flush();
        System.err.flush();
        try {
            Path temp = reply.resolveSibling(reply.getFileName() + ".tmp");
            try (OutputStream o = Files.newOutputStream(temp)) {
                out.store(o, null);
            }
            Files.move(temp, reply, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            code = 2;
        }
        Runtime.getRuntime().halt(code);
    }

    private static Class<?> load(String name) throws ClassNotFoundException {
        return Class.forName(name, false, RunnerMain.class.getClassLoader());
    }

    static List<Found> variants(Class<?> type) {
        List<Found> found = new ArrayList<>();
        for (Method m : type.getDeclaredMethods()) {
            Variant v = m.getAnnotation(Variant.class);
            if (v == null) {
                continue;
            }
            if (!Modifier.isPublic(m.getModifiers()) || Modifier.isStatic(m.getModifiers())) {
                throw new IllegalArgumentException("@Variant method " + m.getName() + " must be public and not static");
            }
            Class<?>[] p = m.getParameterTypes();
            String kind;
            if (v.distributed()) {
                if (p.length != 3 || p[1] != long.class || p[2] != long.class) {
                    throw new IllegalArgumentException("Distributed variant " + m.getName()
                            + " must be (Object input, long from, long to)");
                }
                kind = "DISTRIBUTED";
            } else if (v.parallel()) {
                if (p.length != 2 || p[1] != Parallel.class) {
                    throw new IllegalArgumentException("Parallel variant " + m.getName()
                            + " must be (Object input, Parallel p)");
                }
                kind = "PARALLEL";
            } else {
                if (p.length != 1) {
                    throw new IllegalArgumentException("Variant " + m.getName() + " must take one parameter (input)");
                }
                kind = "SEQUENTIAL";
            }
            if (found.stream().anyMatch(f -> f.name().equals(v.value()))) {
                throw new IllegalArgumentException("Two variants are named \"" + v.value() + "\"");
            }
            found.add(new Found(v.value(), kind, m));
        }
        if (found.isEmpty()) {
            throw new IllegalArgumentException("A Benchmark needs at least one @Variant method");
        }
        return found;
    }

    private static void describe(Class<?> type, Properties out) throws ReflectiveOperationException {
        if (Benchmark.class.isAssignableFrom(type)) {
            List<Found> found = variants(type);
            out.setProperty("kind", "BENCHMARK");
            out.setProperty("variants", Integer.toString(found.size()));
            for (int i = 0; i < found.size(); i++) {
                out.setProperty("variant." + i + ".name", found.get(i).name());
                out.setProperty("variant." + i + ".kind", found.get(i).kind());
            }
            return;
        }
        Method main = type.getMethod("main", String[].class);
        if (!Modifier.isStatic(main.getModifiers())) {
            throw new IllegalArgumentException("main(String[]) must be static");
        }
        out.setProperty("kind", "MAIN");
    }

    private static Benchmark instance(Class<?> type) throws ReflectiveOperationException {
        return (Benchmark) type.getDeclaredConstructor().newInstance();
    }

    private static Found find(Class<?> type, String name) {
        return variants(type).stream().filter(f -> f.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No variant named \"" + name + "\""));
    }

    /** Runs a variant on {@code threads} threads (slices on a pool for distributed variants). */
    static Object run(Benchmark b, Found f, Object input, int n, int threads) throws ReflectiveOperationException {
        switch (f.kind()) {
            case "PARALLEL" -> {
                try (ParallelPool pool = new ParallelPool(threads)) {
                    return f.method().invoke(b, input, pool);
                }
            }
            case "DISTRIBUTED" -> {
                int slices = threads <= 1 ? 1 : threads * 2;
                try (ParallelPool pool = new ParallelPool(threads)) {
                    List<Object> parts = pool.map(slices, s -> {
                        try {
                            return f.method().invoke(b, input, (long) n * s / slices, (long) n * (s + 1) / slices);
                        } catch (ReflectiveOperationException e) {
                            throw new IllegalStateException(e.getCause() != null ? e.getCause() : e);
                        }
                    });
                    return b.combine(parts);
                }
            }
            default -> {
                return f.method().invoke(b, input);
            }
        }
    }

    private static void check(Class<?> type, int n, long seed, Properties out) throws ReflectiveOperationException {
        Benchmark b = instance(type);
        Object input = b.prepare(n, seed);
        List<Found> found = variants(type);
        for (int i = 0; i < found.size(); i++) {
            Found f = found.get(i);
            long start = System.nanoTime();
            Object result = run(b, f, input, n, "SEQUENTIAL".equals(f.kind()) ? 1 : 2);
            out.setProperty("variant." + i + ".nanos", Long.toString(System.nanoTime() - start));
            out.setProperty("variant." + i + ".name", f.name());
            out.setProperty("variant." + i + ".digest", ResultDigest.of(result));
            out.setProperty("variant." + i + ".preview", ResultDigest.preview(result));
        }
        out.setProperty("variants", Integer.toString(found.size()));
    }

    private static void runMain(Class<?> type, String[] args, Properties out) throws Exception {
        Method main = type.getMethod("main", String[].class);
        Thread self = Thread.currentThread();
        long start = System.nanoTime();
        main.invoke(null, (Object) args);
        // Like the JVM itself, wait for the program's other non-daemon threads before it counts as finished.
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if (t != self && !t.isDaemon() && t.isAlive()) {
                t.join();
            }
        }
        out.setProperty("nanos", Long.toString(System.nanoTime() - start));
    }

    private static void variant(Class<?> type, String name, int n, long seed, int threads, boolean warmUp,
            Properties out) throws ReflectiveOperationException {
        Benchmark b = instance(type);
        Found f = find(type, name);
        Object input = b.prepare(n, seed);
        if (warmUp) {
            run(b, f, input, n, threads);
        }
        long start = System.nanoTime();
        Object result = run(b, f, input, n, threads);
        out.setProperty("nanos", Long.toString(System.nanoTime() - start));
        out.setProperty("digest", ResultDigest.of(result));
        out.setProperty("preview", ResultDigest.preview(result));
    }

    private static void slice(Class<?> type, String name, int n, long seed, long from, long to, Path file,
            Properties out) throws ReflectiveOperationException, IOException {
        Benchmark b = instance(type);
        Found f = find(type, name);
        if (!"DISTRIBUTED".equals(f.kind())) {
            throw new IllegalArgumentException(name + " is not a distributed variant");
        }
        Object input = b.prepare(n, seed);
        long start = System.nanoTime();
        Object part = f.method().invoke(b, input, from, to);
        out.setProperty("nanos", Long.toString(System.nanoTime() - start));
        if (part != null && !(part instanceof Serializable)) {
            throw new IllegalArgumentException("A distributed variant must return a Serializable value (numbers, "
                    + "arrays, lists), got " + part.getClass().getName());
        }
        try (ObjectOutputStream o = new ObjectOutputStream(Files.newOutputStream(file))) {
            o.writeObject(part);
        }
    }

    private static void combine(Class<?> type, String[] files, Properties out)
            throws ReflectiveOperationException, IOException, ClassNotFoundException {
        Benchmark b = instance(type);
        List<Object> parts = new ArrayList<>();
        for (String file : files) {
            try (InputStream in = Files.newInputStream(Path.of(file)); ObjectInputStream o = new ObjectInputStream(in)) {
                parts.add(o.readObject());
            }
        }
        long start = System.nanoTime();
        Object result = b.combine(parts);
        out.setProperty("nanos", Long.toString(System.nanoTime() - start));
        out.setProperty("digest", ResultDigest.of(result));
        out.setProperty("preview", ResultDigest.preview(result));
    }
}
