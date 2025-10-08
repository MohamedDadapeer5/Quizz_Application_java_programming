package com.quizapp.core;

import com.quizapp.model.Feedback;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Simple CSV-backed feedback store. Appends feedback to a file and can read them back. */
public class FeedbackStore {
    private final Path file;

    public FeedbackStore(Path file) {
        this.file = file;
        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) Files.createFile(file);
        } catch (Exception e) { /* ignore for now */ }
    }

    public synchronized void save(Feedback f) {
        try (BufferedWriter w = new BufferedWriter(new FileWriter(file.toFile(), true))) {
            w.write(f.toCSVLine());
            w.newLine();
        } catch (Exception e) {
            System.err.println("Failed to save feedback: " + e.getMessage());
        }
    }

    public synchronized List<Feedback> listAll() {
        if (!Files.exists(file)) return Collections.emptyList();
        List<Feedback> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new FileReader(file.toFile()))) {
            String line;
            while ((line = r.readLine()) != null) {
                try {
                    var f = Feedback.fromCSVLine(line);
                    if (f != null) out.add(f);
                } catch (Exception ex) {
                    System.err.println("Skipping malformed feedback line: " + ex.getMessage());
                }
            }
        } catch (Exception e) {
            System.err.println("Failed to read feedback file: " + e.getMessage());
            return Collections.emptyList();
        }
        return out;
    }
}