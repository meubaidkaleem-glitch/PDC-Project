package org.districompute.program.runner;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

/**
 * Where the child JVM finds the runner and the Program Lab API, and where user programs find the API to compile
 * against: this module's jar or class directory. Inside the application's Spring Boot jar the module is a nested
 * jar ({@code jar:nested:…!/BOOT-INF/lib/…}); it is then copied out once to a temporary file.
 */
public final class RunnerClasspath {

    private static volatile Path cached;

    private RunnerClasspath() {
    }

    /**
     * The runner's class path entry, as a real file or directory.
     *
     * @return the path
     */
    public static synchronized Path path() {
        if (cached != null && Files.exists(cached)) {
            return cached;
        }
        try {
            String location = RunnerMain.class.getProtectionDomain().getCodeSource().getLocation().toString();
            if (location.startsWith("jar:nested:") || location.contains("!/")) {
                cached = extractNested(location);
            } else {
                cached = Path.of(new URI(location));
            }
            return cached;
        } catch (IOException | URISyntaxException | RuntimeException e) {
            throw new IllegalStateException("Cannot locate the Program Lab runner: " + e.getMessage(), e);
        }
    }

    private static Path extractNested(String location) throws IOException {
        // jar:nested:/C:/app/districompute.jar/!BOOT-INF/lib/districompute-program-lab.jar!/
        String spec = location.substring(location.indexOf("nested:") + "nested:".length());
        int split = spec.indexOf("/!");
        String outer = spec.substring(0, split);
        String entry = spec.substring(split + 2);
        if (entry.endsWith("!/")) {
            entry = entry.substring(0, entry.length() - 2);
        }
        if (outer.matches("^/[A-Za-z]:/.*")) {
            outer = outer.substring(1);
        }
        Path target = Files.createTempFile("districompute-program-lab", ".jar");
        target.toFile().deleteOnExit();
        try (JarFile jar = new JarFile(java.net.URLDecoder.decode(outer, java.nio.charset.StandardCharsets.UTF_8))) {
            ZipEntry zip = jar.getEntry(entry);
            if (zip == null) {
                throw new IOException("No " + entry + " in " + outer);
            }
            try (InputStream in = jar.getInputStream(zip)) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return target;
    }
}
