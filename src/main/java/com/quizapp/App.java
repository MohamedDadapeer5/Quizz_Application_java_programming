package com.quizapp;

import com.quizapp.core.AdminManager;
import com.quizapp.core.Leaderboard;
import com.quizapp.core.QuizManager;
import com.quizapp.core.QuizStore;
import com.quizapp.core.Database;
import com.quizapp.model.Question;
import com.quizapp.model.Quiz;

import java.nio.file.Path;
import java.util.*;

public class App {
    public static void main(String[] args) {
        // Setup storage and sample data
        QuizStore store = new QuizStore();
        AdminManager admin = new AdminManager(store);
        admin.createQuiz("General Knowledge", List.of(
                new Question("What is the capital of France?", List.of("Berlin", "London", "Paris", "Rome"), 2),
                new Question("Which planet is known as the Red Planet?", List.of("Earth", "Mars", "Jupiter", "Saturn"), 1),
                new Question("Which language runs on the JVM?", List.of("Python", "C#", "Java", "Rust"), 2)
        ));

    // Initialize DB and DB-backed stores
    Database database = new Database(Path.of("data", "quiz.db"));
    // fallback stores
    com.quizapp.core.UserStore fileUserStore = new com.quizapp.core.UserStore(Path.of("data", "users.csv"));
    com.quizapp.core.QuizStore memQuizStore = new com.quizapp.core.QuizStore();
    com.quizapp.core.AttemptStore fileAttemptStore = new com.quizapp.core.AttemptStore(Path.of("data", "attempts.csv"));

    var userStore = database.isAvailable() ? new com.quizapp.core.DbUserStore(database) : null;
    var quizStore = database.isAvailable() ? new com.quizapp.core.DbQuizStore(database) : null;
    var attemptStore = database.isAvailable() ? new com.quizapp.core.DbAttemptStore(database) : null;
    if (!database.isAvailable()) System.out.println("DB unavailable - falling back to file/in-memory stores");
    try (Scanner sc = new Scanner(System.in)) {

        String loggedIn = null;
    // authentication loop
        while (loggedIn == null) {
            System.out.println("Welcome — please 1) Login 2) Sign up 3) Continue as guest");
            System.out.print("Choose: ");
            String a = sc.nextLine().trim();
            if (a.equals("3")) { loggedIn = "anonymous"; break; }
                if (a.equals("2")) {
                System.out.print("Choose a username: ");
                String u = sc.nextLine().trim();
                if (u.isBlank()) { System.out.println("Username cannot be empty"); continue; }
                boolean exists = database.isAvailable() ? userStore.findByUsername(u).isPresent() : fileUserStore.findByUsername(u).isPresent();
                if (exists) { System.out.println("Username already exists"); continue; }
                System.out.print("Choose a password: ");
                String p = sc.nextLine();
                // Require agreement to terms for sign-up (first-time only)
                System.out.println("\nTerms and Conditions:\nBy creating an account you agree to local data storage of your username and salted password hash. Do not reuse production passwords.");
                System.out.print("Do you agree to the terms? (y/N): ");
                String agree = sc.nextLine().trim().toLowerCase();
                if (!agree.equals("y") && !agree.equals("yes")) { System.out.println("You must agree to the terms to create an account."); continue; }
                if (database.isAvailable()) {
                    String salt = userStore.generateSalt();
                    String h = userStore.hashPassword(salt, p);
                    var user = new com.quizapp.model.User(u, salt, h);
                    if (userStore.save(user)) { System.out.println("Account created. You are now logged in."); loggedIn = u; break; }
                } else {
                    String salt = fileUserStore.generateSalt();
                    String h = fileUserStore.hashPassword(salt, p);
                    var user = new com.quizapp.model.User(u, salt, h);
                    if (fileUserStore.save(user)) { System.out.println("Account created. You are now logged in."); loggedIn = u; break; }
                }
                System.out.println("Failed to create account."); continue;
            }
            if (a.equals("1")) {
                System.out.print("Username: ");
                String u = sc.nextLine().trim();
                var found = database.isAvailable() ? userStore.findByUsername(u) : fileUserStore.findByUsername(u);
                if (found.isEmpty()) { System.out.println("User not found."); continue; }
                System.out.print("Password: ");
                String p = sc.nextLine();
                String h = database.isAvailable() ? userStore.hashPassword(found.get().getSalt(), p) : fileUserStore.hashPassword(found.get().getSalt(), p);
                if (!h.equals(found.get().getPasswordHash())) { System.out.println("Invalid password."); continue; }
                System.out.println("Logged in as " + u);
                loggedIn = u;
            }
        }

        while (true) {
            System.out.println("\nMenu:\n1) Take quiz\n2) View past attempts\n3) Leaderboard\n4) Exit");
            System.out.print("Choose: ");
            String cmd = sc.nextLine().trim();
            if (cmd.equals("4")) break;
            if (cmd.equals("2")) {
                var list = attemptStore.listAll();
                if (list.isEmpty()) {
                    System.out.println("No past attempts.");
                } else {
                    // Render attempts in a column-aligned table
                    printAttemptsTable(list);
                }
                continue;
            }
            if (cmd.equals("3")) {
                // leaderboard
                var attempts = attemptStore.listAll();
                if (attempts.isEmpty()) { System.out.println("No attempts yet."); continue; }
                System.out.println("Select quiz to show leaderboard:");
                List<Quiz> quizzes = new ArrayList<>(store.list());
                for (int i = 0; i < quizzes.size(); i++) System.out.println((i + 1) + ") " + quizzes.get(i).getTitle());
                int qsel = -1; while (qsel < 1 || qsel > quizzes.size()) { System.out.print("Select: "); try { qsel = Integer.parseInt(sc.nextLine().trim()); } catch (Exception e) { qsel = -1; } }
                String qid = quizzes.get(qsel - 1).getId();
                Leaderboard lb = new Leaderboard(attempts);
                System.out.println("Top by best score:");
                var top = lb.topByBestScore(qid, 10);
                printLeaderboardTable(top, false);
                System.out.println("Top by average percentage:");
                var topAvg = lb.topByAverage(qid, 10);
                printLeaderboardTable(topAvg, true);
                continue;
            }
            if (!cmd.equals("1")) continue;

            List<Quiz> quizzes = database.isAvailable() ? quizStore.list() : new ArrayList<>(memQuizStore.list());
            System.out.println("Available quizzes:");
            for (int i = 0; i < quizzes.size(); i++) System.out.println((i + 1) + ") " + quizzes.get(i).getTitle());
            if (quizzes.isEmpty()) { System.out.println("No quizzes available."); continue; }
            int sel = -1;
            while (sel < 1 || sel > quizzes.size()) {
                System.out.print("Select quiz (1-" + quizzes.size() + "): ");
                String selLine = sc.nextLine();
                if (selLine == null || selLine.isBlank()) { System.out.println("Selection cannot be empty."); continue; }
                try { sel = Integer.parseInt(selLine.trim()); }
                catch (NumberFormatException e) { System.out.println("Please enter a number."); sel = -1; }
                if (sel < 1 || sel > quizzes.size()) System.out.println("Selection out of range.");
            }

            Quiz chosen = quizzes.get(sel - 1);
            System.out.println("Starting: " + chosen.getTitle());

            // Ask user if they want a randomized subset of questions
            List<Question> originalQuestions = chosen.getQuestions();
            List<Question> questionsToUse = new ArrayList<>(originalQuestions);
            System.out.print("Do you want a random subset of questions? (y/N): ");
            String randAns = sc.nextLine().trim().toLowerCase();
            if (randAns.equals("y") || randAns.equals("yes")) {
                int max = questionsToUse.size();
                int count = -1;
                while (count < 1 || count > max) {
                    System.out.print("How many questions (1-" + max + "): ");
                    try { count = Integer.parseInt(sc.nextLine().trim()); } catch (Exception e) { count = -1; }
                }
                Collections.shuffle(questionsToUse, new Random());
                questionsToUse = new ArrayList<>(questionsToUse.subList(0, count));
            }

            // Build a temporary quiz object containing only the selected questions so evaluation works normally
            Quiz tempQuiz = new Quiz(chosen.getId() + "-session", chosen.getTitle());
            for (Question q : questionsToUse) tempQuiz.addQuestion(q);
            QuizManager mgr = new QuizManager(tempQuiz);

            String username = loggedIn;

            List<Set<Integer>> answers = new ArrayList<>();
            List<Question> qs = tempQuiz.getQuestions();
            for (int qi = 0; qi < qs.size(); qi++) {
                Question q = qs.get(qi);
                System.out.println();
                System.out.println("Q" + (qi + 1) + ": " + q.getTitle());
                List<String> opts = q.getOptions();
                for (int i = 0; i < opts.size(); i++) System.out.println("  " + (i + 1) + ") " + opts.get(i));
                System.out.print("Enter answer indexes (comma-separated, e.g. 2 or 1,3): ");
                String line = sc.nextLine();
                Set<Integer> chosenIdx = new HashSet<>();
                if (line == null || line.isBlank()) {
                    System.out.println("No answer provided, treating as empty selection.");
                } else {
                    for (String part : line.split(",")) {
                        try {
                            int v = Integer.parseInt(part.trim()) - 1;
                            if (v < 0 || v >= opts.size()) System.out.println("Ignored out-of-range option: " + (v + 1));
                            else chosenIdx.add(v);
                        } catch (NumberFormatException nfe) {
                            System.out.println("Ignored invalid token: '" + part + "'");
                        }
                    }
                }
                answers.add(chosenIdx);

                // Immediate feedback
                boolean correct = q.isCorrect(chosenIdx);
                if (correct) System.out.println("Correct!"); else System.out.println("Incorrect. Correct answer(s): " + formatCorrect(q));
            }

            QuizManager.Result res = mgr.evaluate(answers);
            System.out.println();
            System.out.println("Final results: " + res.getCorrectCount() + " / " + res.getTotal());
            System.out.printf("Score: %.2f%%\n", res.getPercent());

            // Record attempt (with username)
            var attempt = new com.quizapp.model.Attempt(chosen.getId(), chosen.getTitle(), username.isEmpty() ? "anonymous" : username, res.getCorrectCount(), res.getTotal());
            if (database.isAvailable()) attemptStore.save(attempt); else fileAttemptStore.save(attempt);
        }

        // end of interactive menu loop
        System.out.println("Bye");
        }
    }

    private static String formatCorrect(Question q) {
        StringBuilder sb = new StringBuilder();
        List<String> opts = q.getOptions();
        for (Integer i : q.getCorrectIndices()) {
            if (sb.length() > 0) sb.append(", ");
            int display = i + 1;
            String text = i >= 0 && i < opts.size() ? opts.get(i) : "(invalid)";
            sb.append(display).append(") ").append(text);
        }
        return sb.toString();
    }

    private static void printAttemptsTable(List<com.quizapp.model.Attempt> attempts) {
        // columns: Timestamp | Quiz | User | Correct | Total | Percent
        int wTs = "Timestamp".length();
        int wQuiz = "Quiz".length();
        int wUser = "User".length();
        int wCorrect = "Correct".length();
        int wTotal = "Total".length();
        int wPercent = "Percent".length();
        for (var a : attempts) {
            wTs = Math.max(wTs, a.getTimestamp().toString().length());
            wQuiz = Math.max(wQuiz, a.getQuizTitle().length());
            wUser = Math.max(wUser, a.getUsername().length());
            wCorrect = Math.max(wCorrect, String.valueOf(a.getCorrect()).length());
            wTotal = Math.max(wTotal, String.valueOf(a.getTotal()).length());
            wPercent = Math.max(wPercent, String.format("%.2f", a.getPercent()).length());
        }
        String fmt = String.format("%%-%ds | %%-%ds | %%-%ds | %%%ds | %%%ds | %%%ds\n", wTs, wQuiz, wUser, wCorrect, wTotal, wPercent);
        System.out.printf(fmt, "Timestamp", "Quiz", "User", "Correct", "Total", "Percent");
        // separator
        int totalWidth = wTs + 3 + wQuiz + 3 + wUser + 3 + wCorrect + 3 + wTotal + 3 + wPercent;
        System.out.println("-".repeat(Math.max(0, totalWidth)));
        for (var a : attempts) {
            System.out.printf(fmt, a.getTimestamp().toString(), a.getQuizTitle(), a.getUsername(), a.getCorrect(), a.getTotal(), String.format("%.2f", a.getPercent()));
        }
    }

    private static void printLeaderboardTable(List<Leaderboard.Entry> entries, boolean showAvg) {
        // columns: Rank | User | Score/Avg
        int wRank = 4; int wUser = "User".length(); int wVal = showAvg ? "Avg%".length() : "Score".length();
        for (var e : entries) { wUser = Math.max(wUser, e.getUsername().length()); wVal = Math.max(wVal, (showAvg?String.format("%.2f", e.getAvg()):String.valueOf(e.getScore())).length()); }
        String fmt = String.format("%%%dd | %%-%ds | %%%ds\n", wRank, wUser, wVal);
        System.out.printf(fmt, "Rank", "User", showAvg?"Avg%":"Score");
        int totalWidth = wRank + 3 + wUser + 3 + wVal;
        System.out.println("-".repeat(Math.max(0, totalWidth)));
        int rank = 1;
        for (var e : entries) {
            if (showAvg) System.out.printf(fmt, rank++, e.getUsername(), String.format("%.2f", e.getAvg())); else System.out.printf(fmt, rank++, e.getUsername(), e.getScore());
        }
    }
}
