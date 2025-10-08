package com.quizapp;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

public class InsertSql {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: java com.quizapp.InsertSql <sql>");
            System.exit(2);
        }
        String sql = args[0];
        // join remaining args if any
        for (int i = 1; i < args.length; i++) sql += " " + args[i];

        String dbPath = Path.of("data", "quiz.db").toAbsolutePath().toString();
        String url = "jdbc:sqlite:" + dbPath;
        try (Connection c = DriverManager.getConnection(url)) {
            try (Statement s = c.createStatement()) {
                s.execute(sql);
                System.out.println("Executed SQL successfully.");
            }
        }
    }
}
