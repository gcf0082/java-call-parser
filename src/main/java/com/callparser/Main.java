package com.callparser;

import com.callparser.config.ExcludeConfig;
import com.callparser.db.DatabaseManager;
import com.callparser.filter.PackageFilter;
import com.callparser.discovery.ClassDiscovery;
import com.callparser.discovery.ClassEntry;
import com.callparser.parser.ClassFileParser;
import com.callparser.query.QueryEngine;

import java.nio.file.Paths;
import java.util.*;

public class Main {
    public static void main(String[] args) {
        if (args.length == 0) {
            printUsage();
            return;
        }

        String command = args[0];
        String[] rest = Arrays.copyOfRange(args, 1, args.length);

        switch (command.toLowerCase()) {
            case "parse" -> runParse(rest);
            case "query" -> runQuery(rest);
            default -> {
                System.err.println("Unknown command: " + command);
                printUsage();
            }
        }
    }

    static void printUsage() {
        System.out.println("Usage:");
        System.out.println("  java-call-parser parse [options] <input>");
        System.out.println("  java-call-parser query [options]");
        System.out.println();
        System.out.println("Parse options:");
        System.out.println("  --db <file>              SQLite database file (default: calls.db)");
        System.out.println("  --internal <pattern>     Internal package/class pattern (supports *, repeatable)");
        System.out.println("  --nested                 Analyze nested JARs (default: false)");
        System.out.println("  --nested-classes <p>     Classes in nested JARs to process (supports *, repeatable)");
        System.out.println("  --process <pattern>      Packages to process when scanning directory (supports *, repeatable)");
        System.out.println();
        System.out.println("Query options:");
        System.out.println("  --db <file>              SQLite database file (default: calls.db)");
        System.out.println("  --class <pattern>        Filter by class name (supports *, default: all)");
        System.out.println("  --method <pattern>       Filter by method name (supports *, default: all)");
        System.out.println("  --type <type>            internal | external | all (default: all)");
        System.out.println("  --exclude <file>         Exclude patterns YAML file (merged with built-in defaults)");
        System.out.println();
        System.out.println("Examples:");
        System.out.println("  java-call-parser parse --internal 'com.myapp.*' myapp.jar");
        System.out.println("  java-call-parser parse --internal 'com.myapp.*' --process 'com.*' /path/to/classes");
        System.out.println("  java-call-parser parse --internal 'com.myapp.*' --nested --nested-classes 'com.myapp.*' myapp.jar");
        System.out.println("  java-call-parser query");
        System.out.println("  java-call-parser query --type external --exclude my-exclude.yaml");
        System.out.println("  java-call-parser query --class 'com.myapp.*' --method 'create*'");
    }

    static void runParse(String[] args) {
        String dbPath = "calls.db";
        List<String> internalPatterns = new ArrayList<>();
        List<String> nestedClassPatterns = new ArrayList<>();
        List<String> processPatterns = new ArrayList<>();
        boolean nested = false;
        String input = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--db" -> {
                    if (++i >= args.length) { System.err.println("--db requires a value"); return; }
                    dbPath = args[i];
                }
                case "--internal" -> {
                    if (++i >= args.length) { System.err.println("--internal requires a value"); return; }
                    internalPatterns.add(args[i]);
                }
                case "--nested" -> nested = true;
                case "--nested-classes" -> {
                    if (++i >= args.length) { System.err.println("--nested-classes requires a value"); return; }
                    nestedClassPatterns.add(args[i]);
                }
                case "--process" -> {
                    if (++i >= args.length) { System.err.println("--process requires a value"); return; }
                    processPatterns.add(args[i]);
                }
                default -> {
                    if (input != null) { System.err.println("Multiple input paths specified"); return; }
                    input = args[i];
                }
            }
        }

        if (input == null) {
            System.err.println("Error: input path is required");
            return;
        }

        if (internalPatterns.isEmpty()) {
            System.err.println("Warning: no --internal patterns specified, all classes will be treated as external");
            System.err.println("External function query results will be empty. Use --internal to specify project packages.");
        }

        PackageFilter filter = new PackageFilter(internalPatterns, processPatterns, nestedClassPatterns);

        try {
            DatabaseManager db = new DatabaseManager(dbPath);
            db.init();

            ClassDiscovery discovery = new ClassDiscovery(filter, nested);
            List<ClassEntry> entries = discovery.discover(input);

            if (entries.isEmpty()) {
                System.out.println("No class files found to analyze.");
                db.close();
                return;
            }

            System.out.println("Found " + entries.size() + " class files to analyze");

            ClassFileParser parser = new ClassFileParser(db, filter);
            int processed = 0;
            for (ClassEntry entry : entries) {
                parser.parse(entry);
                processed++;
                if (processed % 100 == 0 || processed == entries.size()) {
                    System.out.println("Progress: " + processed + "/" + entries.size());
                }
            }

            db.close();
            System.out.println("Done! Processed " + processed + " classes.");
            System.out.println("Database: " + dbPath);

        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    static void runQuery(String[] args) {
        String dbPath = "calls.db";
        String classPattern = null;
        String methodPattern = null;
        String type = "all";
        String excludePath = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--db" -> {
                    if (++i >= args.length) { System.err.println("--db requires a value"); return; }
                    dbPath = args[i];
                }
                case "--class" -> {
                    if (++i >= args.length) { System.err.println("--class requires a value"); return; }
                    classPattern = args[i];
                }
                case "--method" -> {
                    if (++i >= args.length) { System.err.println("--method requires a value"); return; }
                    methodPattern = args[i];
                }
                case "--type" -> {
                    if (++i >= args.length) { System.err.println("--type requires a value"); return; }
                    type = args[i];
                    if (!Set.of("internal", "external", "all").contains(type)) {
                        System.err.println("--type must be internal, external, or all");
                        return;
                    }
                }
                case "--exclude" -> {
                    if (++i >= args.length) { System.err.println("--exclude requires a value"); return; }
                    excludePath = args[i];
                }
                default -> {
                    System.err.println("Unknown option: " + args[i]);
                    return;
                }
            }
        }

        try {
            List<String> excludePatterns = ExcludeConfig.load(excludePath != null ? Paths.get(excludePath) : null);
            PackageFilter filter = new PackageFilter(List.of(), List.of(), List.of(), excludePatterns);

            DatabaseManager db = new DatabaseManager(dbPath);
            QueryEngine queryEngine = new QueryEngine(db, filter);
            queryEngine.queryFunctions(classPattern, methodPattern, type);
            db.close();
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}
