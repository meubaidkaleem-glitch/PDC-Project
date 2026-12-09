package org.districompute.program.runner;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/**
 * Compiles one Java source file into a {@link ProgramBundle}. Uses the JDK's compiler when the application runs on a
 * JDK, and the Eclipse compiler (ecj) on a JRE, which has none; both compile for Java 21 against the Program Lab API.
 * The bytecode is then checked with {@link BytecodeChecker}.
 */
public final class ProgramCompiler {

    /** Largest accepted source. */
    public static final int MAX_SOURCE = 200_000;

    private static final Pattern PACKAGE = Pattern.compile("^\\s*package\\s+([a-zA-Z_][\\w.]*)\\s*;", Pattern.MULTILINE);
    private static final Pattern PUBLIC_CLASS = Pattern.compile(
            "^\\s*public\\s+(?:(?:final|abstract|sealed|non-sealed|strictfp)\\s+)*(?:class|record|enum|interface)\\s+"
                    + "([A-Za-z_$][\\w$]*)", Pattern.MULTILINE);
    private static final Pattern ANY_CLASS = Pattern.compile(
            "^\\s*(?:(?:final|abstract)\\s+)*(?:class|record)\\s+([A-Za-z_$][\\w$]*)", Pattern.MULTILINE);

    private ProgramCompiler() {
    }

    /**
     * A compiler message.
     *
     * @param kind {@code ERROR} or {@code WARNING}
     * @param line line number (1-based), or 0
     * @param column column (1-based), or 0
     * @param message the message
     */
    public record Message(String kind, long line, long column, String message) {
    }

    /**
     * Outcome of a compilation.
     *
     * @param bundle the program, or {@code null} if it did not compile or failed the check
     * @param messages compiler errors and warnings, and allow-list violations (kind {@code FORBIDDEN})
     * @param compiler which compiler ran
     */
    public record Compilation(ProgramBundle bundle, List<Message> messages, String compiler) {

        /**
         * Whether the program compiled and passed the check.
         *
         * @return {@code true} if it may run
         */
        public boolean ok() {
            return bundle != null;
        }
    }

    /**
     * Compiles a source file.
     *
     * @param source the Java source of one compilation unit
     * @return the outcome
     */
    public static Compilation compile(String source) {
        if (source == null || source.isBlank()) {
            return new Compilation(null, List.of(new Message("ERROR", 0, 0, "The program is empty")), "none");
        }
        if (source.length() > MAX_SOURCE) {
            return new Compilation(null, List.of(new Message("ERROR", 0, 0, "The program is longer than "
                    + MAX_SOURCE + " characters")), "none");
        }
        Matcher pkg = PACKAGE.matcher(source);
        String packageName = pkg.find() ? pkg.group(1) : "";
        Matcher cls = PUBLIC_CLASS.matcher(source);
        String className = cls.find() ? cls.group(1) : null;
        if (className == null) {
            Matcher any = ANY_CLASS.matcher(source);
            className = any.find() ? any.group(1) : null;
        }
        if (className == null) {
            return new Compilation(null, List.of(new Message("ERROR", 0, 0, "No class found: write "
                    + "'public class Name { … }'")), "none");
        }
        String entry = packageName.isEmpty() ? className : packageName + "." + className;
        Path work = null;
        try {
            work = Files.createTempDirectory("districompute-compile");
            Path src = work.resolve("src").resolve(entry.replace('.', '/') + ".java");
            Files.createDirectories(src.getParent());
            Files.writeString(src, source, StandardCharsets.UTF_8);
            Path out = Files.createDirectories(work.resolve("classes"));

            JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
            String name = "javac";
            List<String> options = new ArrayList<>(List.of("-d", out.toString(), "-classpath",
                    RunnerClasspath.path().toString(), "-encoding", "UTF-8", "-proc:none", "-g"));
            if (compiler == null) {
                compiler = new org.eclipse.jdt.internal.compiler.tool.EclipseCompiler();
                name = "ecj";
                options.addAll(List.of("-source", "21", "-target", "21", "-nowarn"));
            } else {
                options.addAll(List.of("--release", "21", "-Xlint:none"));
            }
            DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
            boolean compiled;
            try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, Locale.ROOT,
                    StandardCharsets.UTF_8)) {
                compiled = compiler.getTask(new StringWriter(), files, diagnostics, options, null,
                        files.getJavaFileObjects(src.toFile())).call();
            }
            List<Message> messages = new ArrayList<>();
            for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
                if (d.getKind() == Diagnostic.Kind.ERROR || d.getKind() == Diagnostic.Kind.WARNING
                        || d.getKind() == Diagnostic.Kind.MANDATORY_WARNING) {
                    messages.add(new Message(d.getKind() == Diagnostic.Kind.ERROR ? "ERROR" : "WARNING",
                            Math.max(0, d.getLineNumber()), Math.max(0, d.getColumnNumber()),
                            d.getMessage(Locale.ROOT)));
                }
            }
            if (!compiled || messages.stream().anyMatch(m -> "ERROR".equals(m.kind()))) {
                return new Compilation(null, messages, name);
            }
            Map<String, byte[]> classes = new TreeMap<>();
            try (Stream<Path> walk = Files.walk(out)) {
                for (Path p : walk.filter(p -> p.toString().endsWith(".class")).toList()) {
                    String internal = out.relativize(p).toString().replace('\\', '/');
                    classes.put(internal.substring(0, internal.length() - ".class".length()), Files.readAllBytes(p));
                }
            }
            ProgramBundle bundle = new ProgramBundle(entry, classes);
            List<String> forbidden = BytecodeChecker.check(bundle);
            if (!forbidden.isEmpty()) {
                forbidden.forEach(f -> messages.add(new Message("FORBIDDEN", 0, 0, f)));
                return new Compilation(null, messages, name);
            }
            return new Compilation(bundle, messages, name);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            if (work != null) {
                try (Stream<Path> walk = Files.walk(work)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                } catch (IOException | UncheckedIOException e) {
                    // best effort
                }
            }
        }
    }
}
