package org.districompute.program.runner;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks the compiled classes of a user program against an allow-list before anything runs, on the bytecode rather
 * than the source (so no spelling or obfuscation gets around it). Allowed: the program's own classes, the Program
 * Lab API, and computation-only parts of the JDK ({@code java.lang} core types, {@code java.util} and its
 * sub-packages, {@code java.math}, {@code java.text}, {@code java.time}, in-memory {@code java.io} streams). Refused:
 * files, network, processes, reflection, class loading, native code, {@code System.exit} and similar.
 *
 * <p>This is one layer: programs also run in a separate, short-lived JVM with a memory cap, a time limit, an empty
 * environment and a throwaway working directory. It is meant for trusted users of a shared machine, not for code
 * from the internet.
 */
public final class BytecodeChecker {

    private static final Pattern TYPE = Pattern.compile("L([a-zA-Z0-9_/$]+);");

    private static final Set<String> BLOCKED_LANG = Set.of("java/lang/ProcessBuilder",
            "java/lang/Process", "java/lang/ProcessHandle", "java/lang/ClassLoader", "java/lang/SecurityManager",
            "java/lang/Module", "java/lang/ModuleLayer", "java/lang/StackWalker", "java/lang/ClassValue",
            "java/lang/InheritableThreadLocal", "java/lang/Compiler");
    private static final Set<String> ALLOWED_LANG_SUB = Set.of("java/lang/annotation/", "java/lang/constant/",
            "java/lang/runtime/");
    private static final Set<String> ALLOWED_INVOKE = Set.of("java/lang/invoke/LambdaMetafactory",
            "java/lang/invoke/StringConcatFactory", "java/lang/invoke/MethodHandles$Lookup",
            "java/lang/invoke/MethodHandles", "java/lang/invoke/MethodHandle", "java/lang/invoke/MethodType",
            "java/lang/invoke/CallSite", "java/lang/invoke/TypeDescriptor", "java/lang/invoke/TypeDescriptor$OfField");
    private static final Set<String> BOOTSTRAP_OWNERS = Set.of("java/lang/invoke/LambdaMetafactory",
            "java/lang/invoke/StringConcatFactory", "java/lang/runtime/ObjectMethods",
            "java/lang/runtime/SwitchBootstraps");
    private static final Set<String> ALLOWED_IO = Set.of("PrintStream", "InputStream", "OutputStream",
            "BufferedReader", "BufferedWriter", "InputStreamReader", "OutputStreamWriter", "Reader", "Writer",
            "PrintWriter", "StringReader", "StringWriter", "IOException", "UncheckedIOException", "Serializable",
            "Closeable", "Flushable", "ByteArrayInputStream", "ByteArrayOutputStream", "DataInputStream",
            "DataOutputStream", "EOFException", "BufferedInputStream", "BufferedOutputStream", "FilterInputStream",
            "FilterOutputStream", "CharArrayReader", "CharArrayWriter", "StreamTokenizer", "LineNumberReader",
            "PushbackReader", "Console");
    private static final Set<String> BLOCKED_UTIL = Set.of("java/util/ServiceLoader", "java/util/zip/ZipFile",
            "java/util/logging/FileHandler", "java/util/Scanner$FileInput");
    private static final List<String> BLOCKED_UTIL_PREFIX = List.of("java/util/prefs/", "java/util/jar/",
            "java/util/spi/");
    private static final Map<String, Set<String>> BLOCKED_METHODS = Map.of(
            "java/lang/System", Set.of("exit", "load", "loadLibrary", "setSecurityManager", "getSecurityManager",
                    "mapLibraryName", "console", "inheritedChannel", "getLogger"),
            "java/lang/Class", Set.of("forName", "getMethod", "getMethods", "getDeclaredMethod", "getDeclaredMethods",
                    "getConstructor", "getConstructors", "getDeclaredConstructor", "getDeclaredConstructors",
                    "getField", "getFields", "getDeclaredField", "getDeclaredFields", "newInstance", "getClassLoader",
                    "getResource", "getResourceAsStream", "getModule", "getProtectionDomain", "getRecordComponents",
                    "getEnclosingMethod", "getEnclosingConstructor"),
            "java/lang/Thread", Set.of("getContextClassLoader", "setContextClassLoader", "getAllStackTraces",
                    "setDefaultUncaughtExceptionHandler"),
            "java/io/Console", Set.of("reader", "readLine", "readPassword"),
            "java/lang/Runtime", Set.of("exec", "exit", "halt", "load", "loadLibrary", "addShutdownHook",
                    "removeShutdownHook"));

    private BytecodeChecker() {
    }

    /**
     * Checks a bundle.
     *
     * @param bundle the compiled program
     * @return every violation, as readable messages; empty if the program may run
     */
    public static List<String> check(ProgramBundle bundle) {
        Set<String> own = bundle.classes().keySet();
        Set<String> problems = new TreeSet<>();
        for (Map.Entry<String, byte[]> e : bundle.classes().entrySet()) {
            try {
                inspect(e.getKey(), e.getValue(), own, problems);
            } catch (IOException | RuntimeException ex) {
                problems.add(e.getKey().replace('/', '.') + ": unreadable class file (" + ex.getMessage() + ")");
            }
        }
        return new ArrayList<>(problems);
    }

    static boolean typeAllowed(String internal, Set<String> own) {
        String type = internal;
        while (type.startsWith("[")) {
            type = type.substring(1);
        }
        if (type.length() == 1) {
            return true;
        }
        if (type.startsWith("L") && type.endsWith(";")) {
            type = type.substring(1, type.length() - 1);
        }
        if (own.contains(type) || own.contains(type.contains("$") ? type.substring(0, type.indexOf('$')) : type)) {
            return true;
        }
        if (type.startsWith("org/districompute/program/")) {
            return type.indexOf('/', "org/districompute/program/".length()) < 0;
        }
        String top = type.contains("$") ? type.substring(0, type.indexOf('$')) : type;
        if (type.startsWith("java/lang/")) {
            if (type.startsWith("java/lang/invoke/")) {
                return ALLOWED_INVOKE.contains(type);
            }
            String rest = type.substring("java/lang/".length());
            if (rest.contains("/")) {
                return ALLOWED_LANG_SUB.stream().anyMatch(type::startsWith);
            }
            return !BLOCKED_LANG.contains(top);
        }
        if (type.startsWith("java/util/")) {
            return !BLOCKED_UTIL.contains(type) && BLOCKED_UTIL_PREFIX.stream().noneMatch(type::startsWith);
        }
        if (type.startsWith("java/math/") || type.startsWith("java/text/") || type.startsWith("java/time/")) {
            return true;
        }
        if (type.startsWith("java/io/")) {
            String rest = top.substring("java/io/".length());
            return !rest.contains("/") && ALLOWED_IO.contains(rest);
        }
        if (type.startsWith("java/nio/")) {
            String rest = type.substring("java/nio/".length());
            return !rest.contains("/") || rest.startsWith("charset/");
        }
        return false;
    }

    private static void inspect(String name, byte[] bytes, Set<String> own, Set<String> problems) throws IOException {
        String where = name.replace('/', '.');
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (in.readInt() != 0xCAFEBABE) {
            throw new IOException("not a class file");
        }
        in.readUnsignedShort();
        in.readUnsignedShort();
        int count = in.readUnsignedShort();
        String[] utf8 = new String[count];
        int[] classIndex = new int[count];
        int[][] refs = new int[count][];
        int[][] nameAndType = new int[count][];
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            switch (tag) {
                case 1 -> utf8[i] = in.readUTF();
                case 3, 4 -> in.readInt();
                case 5, 6 -> {
                    in.readLong();
                    i++;
                }
                case 7 -> classIndex[i] = in.readUnsignedShort();
                case 8, 16, 19, 20 -> in.readUnsignedShort();
                case 9, 10, 11 -> refs[i] = new int[] {tag, in.readUnsignedShort(), in.readUnsignedShort()};
                case 12 -> nameAndType[i] = new int[] {in.readUnsignedShort(), in.readUnsignedShort()};
                case 15 -> {
                    in.readUnsignedByte();
                    in.readUnsignedShort();
                }
                case 17, 18 -> {
                    in.readUnsignedShort();
                    in.readUnsignedShort();
                }
                default -> throw new IOException("unknown constant tag " + tag);
            }
        }
        for (int i = 1; i < count; i++) {
            if (classIndex[i] != 0 && !typeAllowed(utf8[classIndex[i]], own)) {
                problems.add(where + " uses " + readable(utf8[classIndex[i]]) + ", which programs may not use");
            }
            if (utf8[i] != null && (utf8[i].startsWith("(") || utf8[i].startsWith("L") || utf8[i].startsWith("["))
                    && utf8[i].indexOf(';') > 0) {
                Matcher m = TYPE.matcher(utf8[i]);
                while (m.find()) {
                    if (!typeAllowed(m.group(1), own)) {
                        problems.add(where + " uses " + readable(m.group(1)) + ", which programs may not use");
                    }
                }
            }
            if (refs[i] != null && refs[i][0] != 9) {
                String owner = utf8[classIndex[refs[i][1]]];
                String method = utf8[nameAndType[refs[i][2]][0]];
                Set<String> blocked = BLOCKED_METHODS.get(owner);
                if (blocked != null && blocked.contains(method)) {
                    problems.add(where + " calls " + readable(owner) + "." + method + ", which programs may not call");
                }
                if (owner.startsWith("java/lang/invoke/") && !BOOTSTRAP_OWNERS.contains(owner)) {
                    problems.add(where + " calls " + readable(owner) + "." + method
                            + " (method handles are not available to programs)");
                }
            }
        }
    }

    private static String readable(String internal) {
        String type = internal;
        while (type.startsWith("[")) {
            type = type.substring(1);
        }
        if (type.startsWith("L") && type.endsWith(";")) {
            type = type.substring(1, type.length() - 1);
        }
        return type.replace('/', '.').replace('$', '.');
    }
}
