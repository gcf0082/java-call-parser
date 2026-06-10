package com.callparser.discovery;

import com.callparser.filter.PackageFilter;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarInputStream;
import java.util.jar.JarEntry;

public class ClassDiscovery {
    private final PackageFilter filter;
    private final boolean analyzeNestedJars;

    public ClassDiscovery(PackageFilter filter, boolean analyzeNestedJars) {
        this.filter = filter;
        this.analyzeNestedJars = analyzeNestedJars;
    }

    public List<ClassEntry> discover(String inputPath) throws IOException {
        File input = new File(inputPath);
        if (!input.exists()) {
            throw new IOException("Input path does not exist: " + inputPath);
        }

        if (input.isDirectory()) {
            return discoverDirectory(input, input);
        }

        List<ClassEntry> entries = new ArrayList<>();
        if (input.getName().endsWith(".jar")) {
            discoverJar(input, entries, true);
        } else if (input.getName().endsWith(".class")) {
            byte[] bytes = Files.readAllBytes(input.toPath());
            String className = input.getName().replaceAll("\\.class$", "");
            if (filter.shouldProcess(className)) {
                entries.add(new ClassEntry(className, bytes, input.getAbsolutePath()));
            }
        } else {
            throw new IOException("Unsupported file type: " + input.getName());
        }
        return entries;
    }

    private List<ClassEntry> discoverDirectory(File root, File dir) throws IOException {
        List<ClassEntry> entries = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files == null) return entries;

        for (File f : files) {
            if (f.isDirectory()) {
                entries.addAll(discoverDirectory(root, f));
            } else if (f.getName().endsWith(".jar")) {
                discoverJar(f, entries, true);
            } else if (f.getName().endsWith(".class")) {
                String className = inferClassName(root, f);
                if (filter.shouldProcess(className)) {
                    byte[] bytes = Files.readAllBytes(f.toPath());
                    String relPath = root.toPath().relativize(f.toPath()).toString();
                    entries.add(new ClassEntry(className, bytes, relPath));
                }
            }
        }
        return entries;
    }

    private void discoverJar(File jarFile, List<ClassEntry> entries, boolean topLevel) throws IOException {
        try (JarInputStream jis = new JarInputStream(new FileInputStream(jarFile))) {
            JarEntry entry;
            while ((entry = jis.getNextJarEntry()) != null) {
                String name = entry.getName();
                if (entry.isDirectory()) continue;

                if (name.endsWith(".class")) {
                    String className = name.replace('/', '.').replaceAll("\\.class$", "");
                    if (!topLevel && !filter.shouldProcessNested(className)) continue;
                    if (!filter.shouldProcess(className)) continue;
                    byte[] bytes = readEntry(jis);
                    entries.add(new ClassEntry(className, bytes, jarFile.getAbsolutePath()));
                } else if (name.endsWith(".jar") && topLevel && analyzeNestedJars) {
                    byte[] nestedJarBytes = readEntry(jis);
                    File tempFile = File.createTempFile("nested_", ".jar");
                    tempFile.deleteOnExit();
                    Files.write(tempFile.toPath(), nestedJarBytes);
                    discoverJar(tempFile, entries, false);
                }
            }
        }
    }

    private byte[] readEntry(JarInputStream jis) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int len;
        while ((len = jis.read(buffer)) != -1) {
            baos.write(buffer, 0, len);
        }
        return baos.toByteArray();
    }

    private String inferClassName(File root, File classFile) {
        Path relative = root.toPath().relativize(classFile.toPath());
        return relative.toString().replace(File.separatorChar, '.').replaceAll("\\.class$", "");
    }
}
