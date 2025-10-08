package com.quizapp;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

public class GenUser {
    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: java com.quizapp.GenUser <username> <password>");
            System.exit(2);
        }
        String username = args[0];
        String password = args[1];

        // generate 16-byte salt
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String saltB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(salt);

        // PBKDF2WithHmacSHA256
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(password.toCharArray(), salt, 65536, 256);
        javax.crypto.SecretKeyFactory skf = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] hash = skf.generateSecret(spec).getEncoded();
        String hashB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(hash);

        String id = UUID.randomUUID().toString();
        String now = Instant.now().toString();

        String sql = String.format("INSERT INTO users (id,username,salt,passwordHash,createdAt) VALUES ('%s','%s','%s','%s','%s');",
                id, escape(username), saltB64, hashB64, now);
        System.out.println(sql);
    }

    private static String escape(String s) {
        return s.replace("'","''");
    }
}
