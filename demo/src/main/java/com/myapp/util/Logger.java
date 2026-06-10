package com.myapp.util;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Logger {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static void info(String msg) {
        write("INFO", msg, null);
    }

    public static void error(String msg, Throwable t) {
        write("ERROR", msg, t);
    }

    private static void write(String level, String msg, Throwable t) {
        String line = "[" + LocalDateTime.now().format(FMT) + "] " + level + " " + msg;
        System.out.println(line);
        if (t != null) {
            t.printStackTrace();
        }
        try (PrintWriter pw = new PrintWriter(new FileWriter("app.log", true))) {
            pw.println(line);
            if (t != null) {
                t.printStackTrace(pw);
            }
        } catch (IOException e) {
            System.err.println("log write failed: " + e.getMessage());
        }
    }
}
