package com.quizapp;

import com.quizapp.core.QuizManager;
import com.quizapp.model.Question;
import com.quizapp.model.Quiz;

import java.util.List;
import java.util.Set;

public class TestQuizManager {
    public static void main(String[] args) {
        Quiz q = new Quiz("t1", "Test Quiz");
        q.addQuestion(new Question("Q1", List.of("A","B","C"), Set.of(0)));
        q.addQuestion(new Question("Q2", List.of("X","Y","Z"), Set.of(1,2)));

        QuizManager mgr = new QuizManager(q);
        var answers = List.of(Set.of(0), Set.of(1,2));
        var res = mgr.evaluate(answers);
        System.out.println("Correct: " + res.getCorrectCount() + "/" + res.getTotal());
    }
}
