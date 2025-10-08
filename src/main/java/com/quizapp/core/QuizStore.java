package com.quizapp.core;

import com.quizapp.model.Quiz;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Simple in-memory store for quizzes. Not persistent. */
public class QuizStore {
    private final Map<String, Quiz> store = new HashMap<>();

    public void save(Quiz quiz) {
        store.put(quiz.getId(), quiz);
    }

    public Quiz get(String id) { return store.get(id); }

    public void delete(String id) { store.remove(id); }

    public Collection<Quiz> list() { return store.values(); }
}
