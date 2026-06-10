package com.callparser.query;

import com.callparser.db.DatabaseManager;
import com.callparser.db.DatabaseManager.FuncInfo;
import com.callparser.db.DatabaseManager.CallerInfo;
import com.callparser.db.DatabaseManager.CalleeInfo;
import com.callparser.filter.PackageFilter;

import java.util.*;

public class QueryEngine {
    private final DatabaseManager db;
    private final PackageFilter filter;

    public QueryEngine(DatabaseManager db) {
        this(db, new PackageFilter(List.of(), List.of(), List.of()));
    }

    public QueryEngine(DatabaseManager db, PackageFilter filter) {
        this.db = db;
        this.filter = filter;
    }

    public void queryFunctions(String classPattern, String methodPattern, String type) throws Exception {
        Boolean isInternal = switch (type.toLowerCase()) {
            case "internal" -> true;
            case "external" -> false;
            default -> null;
        };

        List<FuncInfo> functions = db.queryFunctions(classPattern, methodPattern, isInternal);

        List<FuncInfo> filtered = new ArrayList<>();
        for (FuncInfo f : functions) {
            if (!type.equals("internal") && filter.isExcluded(f.className())) continue;
            filtered.add(f);
        }

        if (filtered.isEmpty()) {
            System.out.println("No functions found matching criteria.");
            return;
        }

        System.out.println("\n=== Functions Matching Criteria ===\n");

        boolean applyExclude = !type.equals("internal");

        for (FuncInfo func : filtered) {
            String tag = func.isInternal() ? "internal" : "external";
            System.out.println("  [" + tag + "] " + func.className() + "." + func.methodName() + func.descriptor());

            List<CallerInfo> callers = db.queryCallers(func.methodId());
            if (!callers.isEmpty()) {
                Set<String> seen = new LinkedHashSet<>();
                for (CallerInfo ci : callers) {
                    if (applyExclude && filter.isExcluded(ci.className())) continue;
                    seen.add("      <- " + ci.className() + "." + ci.methodName() + ci.descriptor()
                        + " (" + simpleLoc(ci.sourceJar(), ci.lineNumber()) + ")");
                }
                if (!seen.isEmpty()) {
                    System.out.println("    Called from:");
                    for (String s : seen) System.out.println(s);
                }
            }

            List<CalleeInfo> callees = db.queryCallees(func.methodId());
            if (!callees.isEmpty()) {
                Set<String> seen = new LinkedHashSet<>();
                for (CalleeInfo ci : callees) {
                    if (applyExclude && filter.isExcluded(ci.className())) continue;
                    String loc = simpleLoc(ci.sourceJar(), ci.lineNumber());
                    seen.add("      -> " + ci.className() + "." + ci.methodName() + ci.descriptor()
                        + " (" + loc + ")");
                }
                if (!seen.isEmpty()) {
                    System.out.println("    Calls to:");
                    for (String s : seen) System.out.println(s);
                }
            }

            System.out.println();
        }

        System.out.println("Total functions: " + filtered.size());
    }

    private String simpleLoc(String sourceJar, Integer lineNumber) {
        if (sourceJar == null) return lineNumber != null ? ":" + lineNumber : "";
        String file = sourceJar.contains("/") ? sourceJar.substring(sourceJar.lastIndexOf('/') + 1) : sourceJar;
        return lineNumber != null ? file + ":" + lineNumber : file;
    }
}
