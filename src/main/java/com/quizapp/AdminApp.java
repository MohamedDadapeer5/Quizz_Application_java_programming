package com.quizapp;

import com.quizapp.core.AdminManager;
// ...existing imports...
import com.quizapp.core.Database;
import com.quizapp.core.DbQuizStore;
import com.quizapp.core.DbQuizStoreAdapter;
import java.nio.file.Path;
import com.quizapp.model.Question;
import com.quizapp.model.Quiz;

import java.util.*;

public class AdminApp {
    public static void main(String[] args) {
    Database database = new Database(Path.of("data", "quiz.db"));
    com.quizapp.core.QuizStore inMemory = new com.quizapp.core.QuizStore();
    com.quizapp.core.QuizStore store;
    if (database.isAvailable()) {
        var dbStore = new DbQuizStore(database);
        store = new DbQuizStoreAdapter(dbStore);
    } else {
        System.out.println("DB unavailable - using in-memory QuizStore (non-persistent)");
        store = inMemory;
    }
    AdminManager admin = new AdminManager(store);
    try (Scanner sc = new Scanner(System.in)) {

    while (true) {
            System.out.println("\nAdmin Menu:\n1) List quizzes\n2) Create quiz\n3) Edit quiz title\n4) Delete quiz\n5) Add question\n6) Remove question\n7) Exit");
            System.out.print("Choose: ");
            String line = sc.nextLine();
            switch (line.trim()) {
                case "1":
                    for (Quiz q : store.list()) {
                        System.out.println(q.getId() + " - " + q.getTitle() + " (" + q.size() + " questions)");
                    }
                    break;
                case "2":
                    System.out.print("Title: ");
                    String title = sc.nextLine();
                    Quiz created = admin.createQuiz(title, null);
                    System.out.println("Created quiz: " + created.getId());
                    break;
                case "3":
                    System.out.print("Quiz id: ");
                    String id = sc.nextLine();
                    Quiz found = store.get(id);
                    if (found == null) { System.out.println("Quiz not found: " + id); break; }
                    System.out.print("New title: ");
                    String t = sc.nextLine();
                    if (t == null || t.isBlank()) { System.out.println("Title cannot be empty."); break; }
                    admin.updateQuizTitle(id, t);
                    System.out.println("Updated.");
                    break;
                case "4":
                    System.out.print("Quiz id: ");
                    String did = sc.nextLine();
                    if (store.get(did) == null) { System.out.println("Quiz not found: " + did); break; }
                    admin.deleteQuiz(did);
                    System.out.println("Deleted.");
                    break;
                case "5":
                    System.out.print("Quiz id: ");
                    String qid = sc.nextLine();
                    if (store.get(qid) == null) { System.out.println("Quiz not found: " + qid); break; }
                    System.out.print("Question title: ");
                    String qtitle = sc.nextLine();
                    List<String> opts = new ArrayList<>();
                    while (true) {
                        System.out.print("Add option (empty to finish): ");
                        String o = sc.nextLine();
                        if (o == null || o.isBlank()) break;
                        opts.add(o);
                    }
                    if (opts.size() < 2) { System.out.println("A question needs at least 2 options."); break; }
                    System.out.print("Enter correct option indexes (comma separated, 1-based): ");
                    String idxs = sc.nextLine();
                    Set<Integer> correct = new HashSet<>();
                    for (String s : idxs.split(",")) {
                        try { int vi = Integer.parseInt(s.trim()) - 1; correct.add(vi); } catch (Exception ignore) {}
                    }
                    if (correct.isEmpty()) { System.out.println("At least one correct option required."); break; }
                    Question qq = new Question(qtitle, opts, correct);
                    admin.addQuestion(qid, qq);
                    System.out.println("Added question.");
                    break;
                case "6":
                    System.out.print("Quiz id: ");
                    String rq = sc.nextLine();
                    Quiz rqQuiz = store.get(rq);
                    if (rqQuiz == null) { System.out.println("Quiz not found: " + rq); break; }
                    System.out.print("Question index (1-based): ");
                    int qi;
                    try { qi = Integer.parseInt(sc.nextLine()) - 1; }
                    catch (Exception ex) { System.out.println("Invalid index."); break; }
                    if (qi < 0 || qi >= rqQuiz.size()) { System.out.println("Index out of range."); break; }
                    admin.removeQuestion(rq, qi);
                    System.out.println("Removed.");
                    break;
                case "7":
                    System.out.println("Bye");
                    return;
                default:
                    System.out.println("Unknown option");
            }
        }
    }
    // close try-with-resources and main
    }
}
