package com.callparser.db;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class DatabaseManager {
    private final Connection conn;

    public DatabaseManager(String dbPath) throws SQLException {
        conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
        try (Statement s = conn.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA synchronous=OFF");
        }
    }

    public void init() throws SQLException {
        try (Statement s = conn.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS classes (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL UNIQUE," +
                "source_jar TEXT," +
                "is_internal INTEGER NOT NULL DEFAULT 0" +
                ")");
            s.execute("CREATE TABLE IF NOT EXISTS methods (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "class_id INTEGER NOT NULL," +
                "name TEXT NOT NULL," +
                "descriptor TEXT NOT NULL," +
                "FOREIGN KEY (class_id) REFERENCES classes(id)," +
                "UNIQUE(class_id, name, descriptor)" +
                ")");
            s.execute("CREATE TABLE IF NOT EXISTS calls (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "caller_method_id INTEGER NOT NULL," +
                "callee_method_id INTEGER NOT NULL," +
                "line_number INTEGER," +
                "FOREIGN KEY (caller_method_id) REFERENCES methods(id)," +
                "FOREIGN KEY (callee_method_id) REFERENCES methods(id)" +
                ")");
            s.execute("CREATE INDEX IF NOT EXISTS idx_classes_name ON classes(name)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_methods_class ON methods(class_id)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_calls_caller ON calls(caller_method_id)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_calls_callee ON calls(callee_method_id)");
        }
    }

    public int findOrCreateClass(String name, String sourceJar, boolean isInternal) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT id, is_internal, source_jar FROM classes WHERE name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int id = rs.getInt("id");
                    String existingJar = rs.getString("source_jar");
                    if (isInternal && rs.getInt("is_internal") == 0) {
                        try (PreparedStatement up = conn.prepareStatement("UPDATE classes SET is_internal = 1 WHERE id = ?")) {
                            up.setInt(1, id);
                            up.executeUpdate();
                        }
                    }
                    if (sourceJar != null && existingJar == null) {
                        try (PreparedStatement up = conn.prepareStatement("UPDATE classes SET source_jar = ? WHERE id = ?")) {
                            up.setString(1, sourceJar);
                            up.setInt(2, id);
                            up.executeUpdate();
                        }
                    }
                    return id;
                }
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT OR IGNORE INTO classes (name, source_jar, is_internal) VALUES (?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, sourceJar);
            ps.setInt(3, isInternal ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) return rs.getInt(1);
            }
        }

        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM classes WHERE name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.getInt("id");
            }
        }
    }

    public int findOrCreateMethod(int classId, String name, String descriptor) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM methods WHERE class_id = ? AND name = ? AND descriptor = ?")) {
            ps.setInt(1, classId);
            ps.setString(2, name);
            ps.setString(3, descriptor);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt("id");
            }
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO methods (class_id, name, descriptor) VALUES (?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, classId);
            ps.setString(2, name);
            ps.setString(3, descriptor);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    public void insertCall(int callerMethodId, int calleeMethodId, Integer lineNumber) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO calls (caller_method_id, callee_method_id, line_number) VALUES (?, ?, ?)")) {
            ps.setInt(1, callerMethodId);
            ps.setInt(2, calleeMethodId);
            if (lineNumber != null) {
                ps.setInt(3, lineNumber);
            } else {
                ps.setNull(3, Types.INTEGER);
            }
            ps.executeUpdate();
        }
    }

    public record FuncInfo(int methodId, String className, String methodName, String descriptor, boolean isInternal, String sourceJar) {}
    public record CallerInfo(String className, String methodName, String descriptor, String sourceJar, Integer lineNumber) {}
    public record CalleeInfo(String className, String methodName, String descriptor, String sourceJar, Integer lineNumber) {}

    public List<FuncInfo> queryFunctions(String classPattern, String methodPattern, Boolean isInternal) throws SQLException {
        StringBuilder sql = new StringBuilder("""
            SELECT m.id, c.name AS class_name, m.name AS method_name,
                   m.descriptor, c.is_internal, c.source_jar
            FROM methods m
            JOIN classes c ON m.class_id = c.id
            WHERE 1=1
            """);

        List<Object> params = new ArrayList<>();

        if (classPattern != null && !classPattern.isEmpty()) {
            sql.append(" AND c.name LIKE ?");
            params.add(classPattern.replace("*", "%"));
        }
        if (methodPattern != null && !methodPattern.isEmpty()) {
            sql.append(" AND m.name LIKE ?");
            params.add(methodPattern.replace("*", "%"));
        }
        if (isInternal != null) {
            sql.append(" AND c.is_internal = ?");
            params.add(isInternal ? 1 : 0);
        }

        sql.append(" ORDER BY c.name, m.name, m.descriptor");

        List<FuncInfo> results = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(new FuncInfo(
                        rs.getInt("id"),
                        rs.getString("class_name"),
                        rs.getString("method_name"),
                        rs.getString("descriptor"),
                        rs.getInt("is_internal") == 1,
                        rs.getString("source_jar")
                    ));
                }
            }
        }
        return results;
    }

    public List<CallerInfo> queryCallers(int methodId) throws SQLException {
        String sql = """
            SELECT rc.name, rm.name, rm.descriptor, rc.source_jar, c.line_number
            FROM calls c
            JOIN methods rm ON c.caller_method_id = rm.id
            JOIN classes rc ON rm.class_id = rc.id
            WHERE c.callee_method_id = ?
            ORDER BY rc.name, rm.name
        """;
        List<CallerInfo> results = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, methodId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int ln = rs.getInt("line_number");
                    results.add(new CallerInfo(
                        rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.wasNull() ? null : ln
                    ));
                }
            }
        }
        return results;
    }

    public List<CalleeInfo> queryCallees(int methodId) throws SQLException {
        String sql = """
            SELECT cc.name, cm.name, cm.descriptor, cc.source_jar, c.line_number
            FROM calls c
            JOIN methods cm ON c.callee_method_id = cm.id
            JOIN classes cc ON cm.class_id = cc.id
            WHERE c.caller_method_id = ?
            ORDER BY cc.name, cm.name
        """;
        List<CalleeInfo> results = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, methodId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int ln = rs.getInt("line_number");
                    results.add(new CalleeInfo(
                        rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.wasNull() ? null : ln
                    ));
                }
            }
        }
        return results;
    }

    public void close() throws SQLException {
        conn.close();
    }
}
