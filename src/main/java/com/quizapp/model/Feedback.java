package com.quizapp.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Feedback submitted by a user after an attempt. Stored as CSV by FeedbackStore. */
public class Feedback {
    private final String id;
    private final String attemptId;
    private final String quizId;
    private final String quizTitle;
    private final String username;
    private final Instant timestamp;
    private final String message;

    public Feedback(String id, String attemptId, String quizId, String quizTitle, String username, Instant timestamp, String message) {
        this.id = Objects.requireNonNull(id);
        this.attemptId = Objects.requireNonNull(attemptId);
        this.quizId = Objects.requireNonNull(quizId);
        this.quizTitle = Objects.requireNonNull(quizTitle);
        this.username = Objects.requireNonNull(username);
        this.timestamp = Objects.requireNonNull(timestamp);
        this.message = Objects.requireNonNull(message);
    }

    public Feedback(String attemptId, String quizId, String quizTitle, String username, String message) {
        this(UUID.randomUUID().toString(), attemptId, quizId, quizTitle, username, Instant.now(), message);
    }

    public String getId() { return id; }
    public String getAttemptId() { return attemptId; }
    public String getQuizId() { return quizId; }
    public String getQuizTitle() { return quizTitle; }
    public String getUsername() { return username; }
    public Instant getTimestamp() { return timestamp; }
    public String getMessage() { return message; }

    // CSV format: id|attemptId|quizId|quizTitle|username|isoTimestamp|message
    public String toCSVLine() {
        String safeTitle = quizTitle.replace("|", "\\|");
        String safeUser = username.replace("|", "\\|");
        String safeMsg = message.replace("|", "\\|");
        return String.join("|", id, attemptId, quizId, safeTitle, safeUser, timestamp.toString(), safeMsg);
    }

    public static Feedback fromCSVLine(String line) {
        if (line == null || line.isBlank()) return null;
        try {
            String[] parts = line.split("\\|", -1);
            if (parts.length < 7) return null;
            String id = parts[0];
            String attemptId = parts[1];
            String quizId = parts[2];
            String quizTitle = parts[3].replace("\\|", "|");
            String username = parts[4].replace("\\|", "|");
            java.time.Instant ts = java.time.Instant.parse(parts[5]);
            String message = parts[6].replace("\\|", "|");
            return new Feedback(id, attemptId, quizId, quizTitle, username, ts, message);
        } catch (Exception e) {
            System.err.println("Malformed feedback CSV line: " + e.getMessage());
            return null;
        }
    }
}