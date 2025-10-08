package com.quizapp.core;

import com.quizapp.model.Attempt;

import java.util.*;
import java.util.stream.Collectors;

/** Computes leaderboards from a list of attempts. */
public class Leaderboard {
    private final List<Attempt> attempts;

    public Leaderboard(List<Attempt> attempts) {
        this.attempts = attempts == null ? List.of() : List.copyOf(attempts);
    }

    public List<Entry> topByBestScore(String quizId, int limit) {
        Map<String, Integer> best = new HashMap<>();
        for (Attempt a : attempts) {
            if (!a.getQuizId().equals(quizId)) continue;
            best.merge(a.getUsername(), a.getCorrect(), Math::max);
        }
        return best.entrySet().stream()
                .map(e -> new Entry(e.getKey(), e.getValue(), 0))
                .sorted(Comparator.comparingInt(Entry::getScore).reversed())
                .limit(limit)
                .collect(Collectors.toList());
    }

    public List<Entry> topByAverage(String quizId, int limit) {
        Map<String, List<Attempt>> grouped = new HashMap<>();
        for (Attempt a : attempts) {
            if (!a.getQuizId().equals(quizId)) continue;
            grouped.computeIfAbsent(a.getUsername(), k -> new ArrayList<>()).add(a);
        }
        List<Entry> out = new ArrayList<>();
        for (var e : grouped.entrySet()) {
            double avg = e.getValue().stream().mapToDouble(x -> x.getPercent()).average().orElse(0.0);
            out.add(new Entry(e.getKey(), (int)Math.round(avg), avg));
        }
        out.sort(Comparator.comparingDouble(Entry::getAvg).reversed());
        if (out.size() > limit) return out.subList(0, limit);
        return out;
    }

    /**
     * Rank users by the total sum of their correct answers for a specific quiz.
     * Returns entries sorted in ascending order of total score (lowest first).
     */
    public List<Entry> topByTotalScore(String quizId, int limit) {
        Map<String, Integer> totals = new HashMap<>();
        for (Attempt a : attempts) {
            if (!a.getQuizId().equals(quizId)) continue;
            totals.merge(a.getUsername(), a.getCorrect(), Integer::sum);
        }
    List<Entry> out = totals.entrySet().stream()
        .map(e -> new Entry(e.getKey(), e.getValue(), 0))
        // sort descending so highest total scores come first
        .sorted(Comparator.comparingInt(Entry::getScore).reversed())
        .limit(limit)
        .collect(Collectors.toList());
        return out;
    }

    public static class Entry {
        private final String username;
        private final int score; // for best
        private final double avg; // for average leaderboard

        public Entry(String username, int score, double avg) {
            this.username = username;
            this.score = score;
            this.avg = avg;
        }

        public String getUsername() { return username; }
        public int getScore() { return score; }
        public double getAvg() { return avg; }
    }
}
