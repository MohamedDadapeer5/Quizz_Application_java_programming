package com.quizapp.core;

import com.quizapp.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DbUserStore {
    private final Database db;

    public DbUserStore(Database db) { this.db = db; }

    public Optional<User> findByUsername(String username) {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("SELECT id,username,salt,passwordHash,createdAt FROM users WHERE username = ?")) {
            p.setString(1, username);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(new User(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), Instant.parse(rs.getString(5))));
            }
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public boolean save(User u) {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("INSERT INTO users (id,username,salt,passwordHash,createdAt) VALUES (?,?,?,?,?)")) {
            p.setString(1, u.getId()); p.setString(2, u.getUsername()); p.setString(3, u.getSalt()); p.setString(4, u.getPasswordHash()); p.setString(5, u.getCreatedAt().toString());
            p.executeUpdate(); return true;
        } catch (Exception e) { System.err.println("Failed to save user to DB: " + e.getMessage()); return false; }
    }

    public String generateSalt() {
        byte[] s = new byte[16]; new java.security.SecureRandom().nextBytes(s); return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(s);
    }

    public String hashPassword(String salt, String password) {
        try {
            byte[] saltBytes = java.util.Base64.getUrlDecoder().decode(salt);
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(password.toCharArray(), saltBytes, 65536, 256);
            javax.crypto.SecretKeyFactory skf = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = skf.generateSecret(spec).getEncoded();
            return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public List<User> listAll() {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("SELECT id,username,salt,passwordHash,createdAt FROM users")) {
            try (ResultSet rs = p.executeQuery()) {
                List<User> out = new ArrayList<>();
                while (rs.next()) out.add(new User(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), Instant.parse(rs.getString(5))));
                return out;
            }
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
