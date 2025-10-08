package com.quizapp.core;

import com.quizapp.model.User;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * Very small CSV-backed user store. Stores lines: id|username|salt|passwordHash
 * Password hashing uses SHA-256 with salt and Base64 encoding. This is educational only.
 */
public class UserStore {
    private final Path file;
    private final SecureRandom rng = new SecureRandom();

    public UserStore(Path file) {
        this.file = file;
        try { Files.createDirectories(file.getParent()); if (!Files.exists(file)) Files.createFile(file); } catch (Exception ignored) {}
    }

    public synchronized Optional<User> findByUsername(String username) {
        return listAll().stream().filter(u -> u.getUsername().equals(username)).findFirst();
    }

    public synchronized List<User> listAll() {
        List<User> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        try (BufferedReader r = new BufferedReader(new FileReader(file.toFile()))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\\|", -1);
                // Expected format: id|username|salt|passwordHash|createdAt
                if (p.length < 5) continue;
                java.time.Instant created;
                try { created = java.time.Instant.parse(p[4]); } catch (Exception e) { created = java.time.Instant.EPOCH; }
                out.add(new User(p[0], p[1], p[2], p[3], created));
            }
        } catch (Exception e) { System.err.println("Failed reading users: " + e.getMessage()); }
        return out;
    }

    public synchronized boolean save(User u) {
        try (BufferedWriter w = new BufferedWriter(new FileWriter(file.toFile(), true))) {
            // Persist createdAt as ISO-8601 string
            w.write(String.join("|", u.getId(), u.getUsername(), u.getSalt(), u.getPasswordHash(), u.getCreatedAt().toString()));
            w.newLine();
            return true;
        } catch (Exception e) { System.err.println("Failed to save user: " + e.getMessage()); return false; }
    }

    public String generateSalt() {
        byte[] s = new byte[16]; rng.nextBytes(s); return Base64.getUrlEncoder().withoutPadding().encodeToString(s);
    }

    public String hashPassword(String salt, String password) {
        try {
            // Use PBKDF2 with HmacSHA256
            byte[] saltBytes = Base64.getUrlDecoder().decode(salt);
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(password.toCharArray(), saltBytes, 65536, 256);
            javax.crypto.SecretKeyFactory skf = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = skf.generateSecret(spec).getEncoded();
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
