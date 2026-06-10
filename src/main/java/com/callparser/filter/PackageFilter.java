package com.callparser.filter;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class PackageFilter {
    private final List<Pattern> internalPatterns;
    private final List<Pattern> processPatterns;
    private final List<Pattern> nestedClassPatterns;
    private final List<Pattern> excludePatterns;

    public PackageFilter(List<String> internal, List<String> process, List<String> nestedClasses) {
        this(internal, process, nestedClasses, List.of());
    }

    public PackageFilter(List<String> internal, List<String> process, List<String> nestedClasses, List<String> exclude) {
        this.internalPatterns = compilePatterns(internal != null ? internal : List.of());
        this.processPatterns = compilePatterns(process != null ? process : List.of());
        this.nestedClassPatterns = compilePatterns(nestedClasses != null ? nestedClasses : List.of());
        this.excludePatterns = compilePatterns(exclude != null ? exclude : List.of());
    }

    private List<Pattern> compilePatterns(List<String> patterns) {
        List<Pattern> result = new ArrayList<>();
        for (String p : patterns) {
            String regex = p
                .replace(".", "\\.")
                .replace("$", "\\$")
                .replace("*", ".*");
            result.add(Pattern.compile("^" + regex + "$"));
            if (regex.endsWith(".*")) {
                String bare = regex.substring(0, regex.length() - 4);
                result.add(Pattern.compile("^" + bare + "$"));
            }
        }
        return result;
    }

    public boolean isInternal(String className) {
        if (internalPatterns.isEmpty()) return false;
        for (Pattern p : internalPatterns) {
            if (p.matcher(className).matches()) return true;
        }
        return false;
    }

    public boolean shouldProcess(String className) {
        if (processPatterns.isEmpty()) return true;
        for (Pattern p : processPatterns) {
            if (p.matcher(className).matches()) return true;
        }
        return false;
    }

    public boolean shouldProcessNested(String className) {
        if (nestedClassPatterns.isEmpty()) return true;
        for (Pattern p : nestedClassPatterns) {
            if (p.matcher(className).matches()) return true;
        }
        return false;
    }

    public boolean hasInternalPatterns() {
        return !internalPatterns.isEmpty();
    }

    public boolean isExcluded(String className) {
        for (Pattern p : excludePatterns) {
            if (p.matcher(className).matches()) return true;
        }
        return false;
    }
}
