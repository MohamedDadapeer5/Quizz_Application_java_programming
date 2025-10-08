package com.quizapp.tools;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;

public class DbInspector {
    public static void main(String[] args) {
        String url = "jdbc:sqlite:data/quiz.db";
        System.out.println("Connecting to: " + url);
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            System.out.println("OK: connected\n");
            ResultSet tables = s.executeQuery("SELECT name, sql FROM sqlite_master WHERE type='table' ORDER BY name");
            System.out.println("Tables and CREATE statements:");
            while (tables.next()) {
                System.out.println("- " + tables.getString("name") + ":");
                System.out.println(tables.getString("sql") + "\n");
            }

            tables.close();

            String[] toInspect = new String[]{"users", "quizzes", "questions", "attempts"};
            for (String t : toInspect) {
                try {
                    System.out.println("--- CONTENTS OF TABLE: " + t + " ---");
                    ResultSet rs = s.executeQuery("SELECT * FROM " + t + " LIMIT 50");
                    ResultSetMetaData md = rs.getMetaData();
                    int cols = md.getColumnCount();
                    // header
                    for (int i = 1; i <= cols; i++) {
                        System.out.print(md.getColumnName(i) + (i==cols?"\n":"\t"));
                    }
                    while (rs.next()) {
                        for (int i = 1; i <= cols; i++) {
                            String v = rs.getString(i);
                            System.out.print((v==null?"<null>":v) + (i==cols?"\n":"\t"));
                        }
                    }
                    rs.close();
                } catch (Exception ex) {
                    System.out.println("(table not present or error) " + ex.getMessage());
                }
                System.out.println();
            }

        } catch (Exception e) {
            System.err.println("Failed to inspect DB: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}
