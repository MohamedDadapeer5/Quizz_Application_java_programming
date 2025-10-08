package com.quizapp.core;

import com.quizapp.model.Quiz;

import java.util.Collection;

/** Adapter to expose DbQuizStore with the same API as the in-memory QuizStore used by AdminManager. */
public class DbQuizStoreAdapter extends QuizStore {
    private final DbQuizStore dbStore;

    public DbQuizStoreAdapter(DbQuizStore dbStore) {
        this.dbStore = dbStore;
    }

    @Override
    public void save(Quiz quiz) {
        dbStore.save(quiz);
    }

    @Override
    public Quiz get(String id) {
        return dbStore.get(id);
    }

    @Override
    public void delete(String id) {
        dbStore.delete(id);
    }

    @Override
    public Collection<Quiz> list() {
        return dbStore.list();
    }
}
