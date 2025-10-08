package com.quizapp.core;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/** Simple SQLite database helper. Creates file and schema if missing. */
public class Database {
    private final String url;

    public Database(Path dbFile) {
        this.url = "jdbc:sqlite:" + dbFile.toAbsolutePath().toString();
        try (Connection c = getConnection()) {
            createSchema(c);
            this.available = true;
        } catch (SQLException e) {
            // Driver not available or cannot open DB; mark unavailable and continue.
            System.err.println("SQLite DB unavailable: " + e.getMessage());
            this.available = false;
        }
    }

    private boolean available = false;

    public boolean isAvailable() { return available; }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url);
    }

    private void createSchema(Connection c) throws SQLException {
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys = ON");
            s.execute("CREATE TABLE IF NOT EXISTS users (id TEXT PRIMARY KEY, username TEXT UNIQUE NOT NULL, salt TEXT NOT NULL, passwordHash TEXT NOT NULL, createdAt TEXT)");
            s.execute("CREATE TABLE IF NOT EXISTS quizzes (id TEXT PRIMARY KEY, title TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS questions (id INTEGER PRIMARY KEY AUTOINCREMENT, quizId TEXT NOT NULL, title TEXT NOT NULL, options TEXT NOT NULL, correctIndices TEXT NOT NULL, FOREIGN KEY(quizId) REFERENCES quizzes(id) ON DELETE CASCADE)");
            s.execute("CREATE TABLE IF NOT EXISTS attempts (id TEXT PRIMARY KEY, quizId TEXT NOT NULL, quizTitle TEXT NOT NULL, username TEXT NOT NULL, timestamp TEXT NOT NULL, correct INTEGER, total INTEGER, FOREIGN KEY(quizId) REFERENCES quizzes(id))");
        }
    }
}
