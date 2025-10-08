package com.quizapp.core;

import com.quizapp.model.Question;
import com.quizapp.model.Quiz;

import java.util.List;
import java.util.UUID;

/**
 * Admin operations: create, edit, delete quizzes in the QuizStore.
 */
public class AdminManager {
    private final QuizStore store;

    public AdminManager(QuizStore store) {
        this.store = store;
    }

    public Quiz createQuiz(String title, List<Question> questions) {
        String id = UUID.randomUUID().toString();
        Quiz q = new Quiz(id, title);
        if (questions != null) {
            for (Question qq : questions) q.addQuestion(qq);
        }
        store.save(q);
        return q;
    }

    public void updateQuizTitle(String id, String newTitle) {
        Quiz q = store.get(id);
        if (q == null) throw new IllegalArgumentException("Quiz not found: " + id);
        q.setTitle(newTitle);
        store.save(q);
    }

    public void deleteQuiz(String id) { store.delete(id); }

    public void addQuestion(String quizId, Question question) {
        Quiz q = store.get(quizId);
        if (q == null) throw new IllegalArgumentException("Quiz not found: " + quizId);
        q.addQuestion(question);
        store.save(q);
    }

    public void removeQuestion(String quizId, int index) {
        Quiz q = store.get(quizId);
        if (q == null) throw new IllegalArgumentException("Quiz not found: " + quizId);
        q.removeQuestion(index);
        store.save(q);
    }

    public Quiz get(String id) { return store.get(id); }
}
