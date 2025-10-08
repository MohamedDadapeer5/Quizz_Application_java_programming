package com.quizapp.core;

import com.quizapp.model.Question;
import com.quizapp.model.Quiz;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Quiz evaluation for multi-select questions. */
public class QuizManager {
    private final Quiz quiz;

    public QuizManager(Quiz quiz) {
        this.quiz = quiz;
    }

    public Quiz getQuiz() { return quiz; }

    /**
     * Evaluate answers where each entry is a set of selected indices for that question.
     * Returns a Result containing per-question correctness and totals.
     */
    public Result evaluate(List<Set<Integer>> answers) {
        List<Question> qs = quiz.getQuestions();
        List<Boolean> perQ = new ArrayList<>();
        int correct = 0;
        for (int i = 0; i < qs.size(); i++) {
            Question q = qs.get(i);
            Set<Integer> sel = (answers != null && i < answers.size()) ? answers.get(i) : Set.of();
            boolean ok = q.isCorrect(sel);
            perQ.add(ok);
            if (ok) correct++;
        }
        return new Result(perQ, correct, qs.size());
    }

    public static class Result {
        private final List<Boolean> perQuestionCorrect;
        private final int correctCount;
        private final int total;

        public Result(List<Boolean> perQuestionCorrect, int correctCount, int total) {
            this.perQuestionCorrect = List.copyOf(perQuestionCorrect);
            this.correctCount = correctCount;
            this.total = total;
        }

        public List<Boolean> getPerQuestionCorrect() { return perQuestionCorrect; }
        public int getCorrectCount() { return correctCount; }
        public int getTotal() { return total; }
        public double getPercent() { return total == 0 ? 0.0 : (correctCount * 100.0 / total); }
    }
}
