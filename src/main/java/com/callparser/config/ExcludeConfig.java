package com.callparser.config;

import org.yaml.snakeyaml.Yaml;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class ExcludeConfig {

    @SuppressWarnings("unchecked")
    public static List<String> load(Path userFile) {
        Set<String> merged = new LinkedHashSet<>();

        merged.addAll(loadFromClasspath("default-exclude.yaml"));

        if (userFile != null && userFile.toFile().exists()) {
            merged.addAll(loadFromFile(userFile));
        }

        return new ArrayList<>(merged);
    }

    @SuppressWarnings("unchecked")
    private static List<String> loadFromClasspath(String resource) {
        InputStream is = ExcludeConfig.class.getClassLoader().getResourceAsStream(resource);
        if (is == null) {
            System.err.println("Warning: built-in " + resource + " not found");
            return List.of();
        }
        Yaml yaml = new Yaml();
        return yaml.loadAs(is, List.class);
    }

    @SuppressWarnings("unchecked")
    private static List<String> loadFromFile(Path path) {
        try (InputStream is = new FileInputStream(path.toFile())) {
            Yaml yaml = new Yaml();
            return yaml.loadAs(is, List.class);
        } catch (Exception e) {
            System.err.println("Warning: failed to load exclude config " + path + ": " + e.getMessage());
            return List.of();
        }
    }
}
