package com.quizapp.core;

import com.quizapp.model.Question;
import com.quizapp.model.Quiz;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

public class DbQuizStore {
    private final Database db;

    public DbQuizStore(Database db) { this.db = db; }

    public void save(Quiz q) {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("INSERT OR REPLACE INTO quizzes (id,title) VALUES (?,?)")) {
            p.setString(1, q.getId()); p.setString(2, q.getTitle()); p.executeUpdate();
            // delete existing questions for simplicity
            try (PreparedStatement d = c.prepareStatement("DELETE FROM questions WHERE quizId = ?")) { d.setString(1, q.getId()); d.executeUpdate(); }
            try (PreparedStatement qi = c.prepareStatement("INSERT INTO questions (quizId,title,options,correctIndices) VALUES (?,?,?,?)")) {
                for (Question qu : q.getQuestions()) {
                    qi.setString(1, q.getId()); qi.setString(2, qu.getTitle()); qi.setString(3, String.join("\u0001", qu.getOptions())); qi.setString(4, String.join(",", qu.getCorrectIndices().stream().map(Object::toString).toArray(String[]::new))); qi.addBatch();
                }
                qi.executeBatch();
            }
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public Quiz get(String id) {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("SELECT id,title FROM quizzes WHERE id = ?")) {
            p.setString(1, id);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) return null;
                Quiz q = new Quiz(rs.getString(1), rs.getString(2));
                try (PreparedStatement qq = c.prepareStatement("SELECT title,options,correctIndices FROM questions WHERE quizId = ? ORDER BY id")) {
                    qq.setString(1, id);
                    try (ResultSet r2 = qq.executeQuery()) {
                        while (r2.next()) {
                            String title = r2.getString(1);
                            String opts = r2.getString(2);
                            String cis = r2.getString(3);
                            List<String> options = List.of(opts.split("\u0001", -1));
                            var set = new java.util.HashSet<Integer>();
                            for (String s : cis.split(",")) try { if (!s.isBlank()) set.add(Integer.parseInt(s)); } catch (Exception ignore) {}
                            q.addQuestion(new Question(title, options, set));
                        }
                    }
                }
                return q;
            }
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public List<Quiz> list() {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("SELECT id,title FROM quizzes")) {
            try (ResultSet rs = p.executeQuery()) {
                List<Quiz> out = new ArrayList<>();
                while (rs.next()) out.add(get(rs.getString(1)));
                return out;
            }
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public void delete(String id) {
        try (Connection c = db.getConnection(); PreparedStatement p = c.prepareStatement("DELETE FROM quizzes WHERE id = ?")) {
            p.setString(1, id);
            p.executeUpdate();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
