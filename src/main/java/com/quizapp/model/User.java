package com.quizapp.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Simple user model for authentication. Passwords are stored as salted SHA-256 hashes in UserStore. */
public class User {
    private final String id;
    private final String username;
    private final String salt;
    private final String passwordHash;
    private final Instant createdAt;

    public User(String id, String username, String salt, String passwordHash, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.username = Objects.requireNonNull(username);
        this.salt = Objects.requireNonNull(salt);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public User(String username, String salt, String passwordHash) {
        this(UUID.randomUUID().toString(), username, salt, passwordHash, Instant.now());
    }

    public String getId() { return id; }
    public String getUsername() { return username; }
    public String getSalt() { return salt; }
    public String getPasswordHash() { return passwordHash; }
    public Instant getCreatedAt() { return createdAt; }
}
