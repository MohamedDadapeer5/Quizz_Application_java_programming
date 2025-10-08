package com.quizapp.core;

import com.quizapp.model.Attempt;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

public class DbAttemptStore {
    private final Database db;

    public DbAttemptStore(Database db) { this.db = db; }

    public void save(Attempt a) {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("INSERT INTO attempts (id,quizId,quizTitle,username,timestamp,correct,total) VALUES (?,?,?,?,?,?,?)")) {
            p.setString(1, a.getId()); p.setString(2, a.getQuizId()); p.setString(3, a.getQuizTitle()); p.setString(4, a.getUsername()); p.setString(5, a.getTimestamp().toString()); p.setInt(6, a.getCorrect()); p.setInt(7, a.getTotal()); p.executeUpdate();
        } catch (Exception e) { System.err.println("Failed to save attempt to DB: " + e.getMessage()); }
    }

    public List<Attempt> listAll() {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("SELECT id,quizId,quizTitle,username,timestamp,correct,total FROM attempts ORDER BY timestamp DESC")) {
            try (ResultSet rs = p.executeQuery()) {
                List<Attempt> out = new ArrayList<>();
                while (rs.next()) out.add(new Attempt(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), java.time.Instant.parse(rs.getString(5)), rs.getInt(6), rs.getInt(7)));
                return out;
            }
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
