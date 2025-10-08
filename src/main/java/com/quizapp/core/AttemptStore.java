package com.quizapp.core;

import com.quizapp.model.Attempt;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Simple CSV-backed attempt store. Appends attempts to a file and can read them back. */
public class AttemptStore {
    private final Path file;

    public AttemptStore(Path file) {
        this.file = file;
        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) Files.createFile(file);
        } catch (Exception e) { /* ignore for now */ }
    }

    public synchronized void save(Attempt a) {
        try (BufferedWriter w = new BufferedWriter(new FileWriter(file.toFile(), true))) {
            w.write(a.toCSVLine());
            w.newLine();
        } catch (Exception e) {
            System.err.println("Failed to save attempt: " + e.getMessage());
            // don't throw to avoid crashing the app; caller can retry or notify user
        }
    }

    public synchronized List<Attempt> listAll() {
        if (!Files.exists(file)) return Collections.emptyList();
        List<Attempt> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new FileReader(file.toFile()))) {
            String line;
            while ((line = r.readLine()) != null) {
                try {
                    var a = Attempt.fromCSVLine(line);
                    if (a != null) out.add(a);
                } catch (Exception ex) {
                    // skip malformed lines but log to stderr
                    System.err.println("Skipping malformed attempt line: " + ex.getMessage());
                }
            }
        } catch (Exception e) {
            System.err.println("Failed to read attempts file: " + e.getMessage());
            return Collections.emptyList();
        }
        return out;
    }
}
