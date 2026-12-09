package org.districompute.program.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

public class RunnerTest {

    public static final String HELLO = """
            import java.util.*;
            public class Hello {
                public static void main(String[] args) {
                    Scanner in = new Scanner(System.in);
                    String name = in.hasNextLine() ? in.nextLine() : "nobody";
                    System.out.println("Hello, " + name + "! args=" + Arrays.toString(args)
                            + " cores=" + Runtime.getRuntime().availableProcessors());
                }
            }
            """;

    public static final String HELLO_ARGS = """
            public class Args {
                public static void main(String[] args) {
                    System.out.println("args=" + java.util.Arrays.toString(args));
                }
            }
            """;

    public static final String PRIMES = """
            package demo;
            import org.districompute.program.*;
            import java.util.*;
            public class Primes implements Benchmark {
                public Object prepare(int n, long seed) { return n; }
                static boolean prime(long x) {
                    if (x < 2) return false;
                    for (long d = 2; d * d <= x; d++) if (x % d == 0) return false;
                    return true;
                }
                @Variant("Trial division")
                public Object trial(Object input) {
                    int n = (Integer) input; long c = 0;
                    for (int i = 0; i < n; i++) if (prime(i)) c++;
                    return c;
                }
                @Variant(value = "Parallel trial division", parallel = true)
                public Object parallel(Object input, Parallel p) {
                    int n = (Integer) input;
                    return p.sum(0, n, i -> prime(i) ? 1 : 0);
                }
                @Variant(value = "Map-reduce", distributed = true)
                public Object part(Object input, long from, long to) {
                    long c = 0;
                    for (long i = from; i < to; i++) if (prime(i)) c++;
                    return c;
                }
                public Object combine(List<Object> parts) {
                    long c = 0;
                    for (Object o : parts) c += (Long) o;
                    return c;
                }
            }
            """;

    private static ProgramLauncher.Result run(ProgramBundle b, String mode, List<String> args, String stdin,
            boolean pinned) {
        return ProgramLauncher.run(new ProgramLauncher.Request(b, mode, args, stdin, 256, 60, pinned, List.of(),
                Map.of()), () -> false, List.of());
    }

    @Test
    void compilesRunsAndCapturesOutput() {
        ProgramCompiler.Compilation c = ProgramCompiler.compile(HELLO);
        assertTrue(c.ok(), c.messages().toString());
        assertEquals("MAIN", run(c.bundle(), "describe", List.of(), null, false).reply().getProperty("kind"));
        ProgramLauncher.Result r = run(c.bundle(), "main", List.of("a", "b"), "Ada\n", false);
        assertTrue(r.ok(), r.failure() + r.stderr());
        assertTrue(r.stdout().startsWith("Hello, Ada! args=[a, b]"), r.stdout());
        assertTrue(r.programNanos() > 0);
    }

    @Test
    void serialRunsArePinnedToOneCore() {
        ProgramBundle b = ProgramCompiler.compile(HELLO).bundle();
        ProgramLauncher.Result r = run(b, "main", List.of(), "x\n", true);
        assertTrue(r.ok(), r.failure() + r.stderr());
        assertTrue(r.stdout().contains("cores=1"), r.stdout());
        assertEquals(ProgramLauncher.canPin(), r.pinned());
    }

    @Test
    void forbiddenCodeIsRejectedOnTheBytecode() {
        ProgramCompiler.Compilation c = ProgramCompiler.compile("""
                public class Evil {
                    public static void main(String[] a) throws Exception {
                        new java.io.File("x").delete();
                        Runtime.getRuntime().exec("calc");
                        Class.forName("java.lang.Runtime");
                        System.exit(3);
                    }
                }
                """);
        assertFalse(c.ok());
        String text = c.messages().toString();
        for (String expected : List.of("java.io.File", "java.lang.Runtime", "Class.forName", "System.exit")) {
            assertTrue(text.contains(expected), expected + " in " + text);
        }
    }

    @Test
    void compileErrorsHaveLines() {
        ProgramCompiler.Compilation c = ProgramCompiler.compile("public class Broken {\n int x = ;\n}\n");
        assertFalse(c.ok());
        assertEquals(2, c.messages().get(0).line());
    }

    @Test
    void benchmarksAreDescribedCheckedAndRun() {
        ProgramCompiler.Compilation c = ProgramCompiler.compile(PRIMES);
        assertTrue(c.ok(), c.messages().toString());
        assertEquals("demo.Primes", c.bundle().entryClass());
        ProgramLauncher.Result d = run(c.bundle(), "describe", List.of(), null, false);
        assertEquals("BENCHMARK", d.reply().getProperty("kind"), d.reply().toString());
        assertEquals("3", d.reply().getProperty("variants"));
        ProgramLauncher.Result check = run(c.bundle(), "check", List.of("20000", "1"), null, false);
        assertTrue(check.ok(), check.failure());
        String digest = check.reply().getProperty("variant.0.digest");
        assertNotNull(digest);
        assertEquals(digest, check.reply().getProperty("variant.1.digest"));
        assertEquals(digest, check.reply().getProperty("variant.2.digest"));
        assertEquals("2262", check.reply().getProperty("variant.0.preview"), "primes below 20,000");
        ProgramLauncher.Result v = run(c.bundle(), "variant", List.of("Parallel trial division", "20000", "1", "4",
                "1"), null, false);
        assertTrue(v.ok(), v.failure());
        assertEquals(digest, v.reply().getProperty("digest"));
    }

    @Test
    void theTimeLimitKillsAProgram() {
        ProgramBundle b = ProgramCompiler.compile("public class Spin { public static void main(String[] a) { "
                + "while (true) { } } }").bundle();
        ProgramLauncher.Result r = ProgramLauncher.run(new ProgramLauncher.Request(b, "main", List.of(), null, 64, 2,
                false, List.of(), Map.of()), () -> false, List.of());
        assertTrue(r.timedOut());
        assertFalse(r.ok());
    }
}
