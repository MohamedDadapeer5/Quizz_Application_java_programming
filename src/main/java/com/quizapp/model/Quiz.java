package com.quizapp.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Quiz {
    private final String id; // simple string id
    private String title;
    private final List<Question> questions = new ArrayList<>();

    public Quiz(String id, String title) {
        this.id = Objects.requireNonNull(id);
        this.title = Objects.requireNonNull(title);
    }

    public String getId() { return id; }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = Objects.requireNonNull(title);
    }

    public void addQuestion(Question q) { questions.add(q); }

    public void removeQuestion(int index) { questions.remove(index); }

    public void setQuestion(int index, Question q) { questions.set(index, q); }

    public List<Question> getQuestions() { return List.copyOf(questions); }

    public int size() { return questions.size(); }

    @Override
    public String toString() {
        return title;
    }
}
