package com.quizapp.model;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A multiple-choice question. Supports one or more correct option indices (0-based).
 */
public class Question {
    private final String title;
    private final List<String> options;
    private final Set<Integer> correctIndices; // 0-based indices, may contain multiple entries

    public Question(String title, List<String> options, Set<Integer> correctIndices) {
        this.title = Objects.requireNonNull(title);
        this.options = List.copyOf(options);
        this.correctIndices = Set.copyOf(correctIndices);
    }

    /** Convenience constructor for single-correct questions. */
    public Question(String title, List<String> options, int correctIndex) {
        this(title, options, Collections.singleton(correctIndex));
    }

    public String getTitle() {
        return title;
    }

    public List<String> getOptions() {
        return options;
    }

    public Set<Integer> getCorrectIndices() {
        return correctIndices;
    }

    /**
     * Checks whether a single selected index is correct (for single-answer usage).
     */
    public boolean isCorrect(int index) {
        return correctIndices.contains(index);
    }

    /**
     * Checks if a set of selected indices matches the correct indices exactly.
     */
    public boolean isCorrect(Set<Integer> selected) {
        return Objects.equals(correctIndices, selected == null ? Collections.emptySet() : Set.copyOf(selected));
    }
}
