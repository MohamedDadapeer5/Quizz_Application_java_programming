package com.quizapp.model;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.UUID;

/** Represents a user's attempt at a quiz. Stored as CSV by AttemptStore. */
public class Attempt {
    private final String id;
    private final String quizId;
    private final String quizTitle;
    private final String username;
    private final Instant timestamp;
    private final int correct;
    private final int total;

    public Attempt(String id, String quizId, String quizTitle, String username, Instant timestamp, int correct, int total) {
        this.id = Objects.requireNonNull(id);
        this.quizId = Objects.requireNonNull(quizId);
        this.quizTitle = Objects.requireNonNull(quizTitle);
        this.username = Objects.requireNonNull(username);
        this.timestamp = Objects.requireNonNull(timestamp);
        this.correct = correct;
        this.total = total;
    }

    public Attempt(String quizId, String quizTitle, String username, int correct, int total) {
        this(UUID.randomUUID().toString(), quizId, quizTitle, username, Instant.now(), correct, total);
    }

    public String getId() { return id; }
    public String getQuizId() { return quizId; }
    public String getQuizTitle() { return quizTitle; }
    public String getUsername() { return username; }
    public Instant getTimestamp() { return timestamp; }
    public int getCorrect() { return correct; }
    public int getTotal() { return total; }
    public double getPercent() { return total == 0 ? 0.0 : (correct * 100.0 / total); }

    // CSV format: id|quizId|quizTitle|username|isoTimestamp|correct|total
    public String toCSVLine() {
        // escape vertical bar in title by replacing
        String safeTitle = quizTitle.replace("|", "\\|");
        String safeUser = username.replace("|", "\\|");
        return String.join("|", id, quizId, safeTitle, safeUser, timestamp.toString(), String.valueOf(correct), String.valueOf(total));
    }

    public static Attempt fromCSVLine(String line) {
        if (line == null || line.isBlank()) return null;
        try {
            String[] parts = line.split("\\|", -1);
            if (parts.length < 7) return null;
            String id = parts[0];
            String quizId = parts[1];
            String quizTitle = parts[2].replace("\\|", "|");
            String username = parts[3].replace("\\|", "|");
            Instant ts;
            try { ts = Instant.parse(parts[4]); } catch (DateTimeParseException e) { ts = Instant.EPOCH; }
            int correct = Integer.parseInt(parts[5]);
            int total = Integer.parseInt(parts[6]);
            return new Attempt(id, quizId, quizTitle, username, ts, correct, total);
        } catch (Exception e) {
            // malformed line
            System.err.println("Malformed attempt CSV line: " + e.getMessage());
            return null;
        }
    }
}
