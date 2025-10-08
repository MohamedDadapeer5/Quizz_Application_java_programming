package com.quizapp;

import com.quizapp.core.*;
import com.quizapp.model.Attempt;
import com.quizapp.model.Question;
import com.quizapp.model.Quiz;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.util.concurrent.atomic.AtomicReference;
import java.nio.file.Path;
import java.util.*;

/**
 * Simple Swing GUI for the Online Quiz Application.
 * Provides login/signup, quiz selection/taking, viewing attempts and leaderboard.
 */
public class GuiApp {
    private final JFrame frame;
    private final DefaultListModel<Quiz> quizListModel = new DefaultListModel<>();
    private final JList<Quiz> quizJList = new JList<>(quizListModel);
    // attempts table model: Timestamp | Quiz | User | Correct | Total | Percent
    private final DefaultTableModel attemptsTableModel = new DefaultTableModel(new Object[]{"Timestamp","Quiz","User","Correct","Total","Percent"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable attemptsTable = new JTable(attemptsTableModel);

    private final Database database;
    private final UserStore fileUserStore;
    private final QuizStore memQuizStore;
    private final AttemptStore fileAttemptStore;
    private final com.quizapp.core.FeedbackStore fileFeedbackStore;
    private final com.quizapp.core.DbUserStore dbUserStore; // nullable when DB unavailable
    private final com.quizapp.core.DbAttemptStore dbAttemptStore; // nullable when DB unavailable
    private final QuizStore quizStore;
    private JLabel statusLabel;
    private JLabel userLabel;

    private String username = "anonymous";
    private boolean isAdmin = false;

    // main panel buttons (made fields so we can toggle visibility based on role)
    private JButton addQuestionBtn;
    private JButton removeQuestionBtn;
    private JButton editBtn;
    private JButton editQuestionBtn;
    private JButton deleteQuizBtn;
    private JButton editTitleBtn;
    private JButton takeBtn;
    private JButton feedbackBtn; // visible to admins only
    private JButton adminConsoleBtn; // open admin console (calls showAdminDialog)

    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                new GuiApp();
            }
        });
    }

    public GuiApp() {
        // Use the system look-and-feel for a more native, modern appearance
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        // Initialize stores similar to App
        database = new Database(Path.of("data", "quiz.db"));
        fileUserStore = new UserStore(Path.of("data", "users.csv"));
        memQuizStore = new QuizStore();
    fileAttemptStore = new AttemptStore(Path.of("data", "attempts.csv"));
    fileFeedbackStore = new com.quizapp.core.FeedbackStore(Path.of("data", "feedback.csv"));

        if (database.isAvailable()) {
            dbUserStore = new DbUserStore(database);
            dbAttemptStore = new DbAttemptStore(database);
            quizStore = new DbQuizStoreAdapter(new DbQuizStore(database));
        } else {
            dbUserStore = null;
            dbAttemptStore = null;
            quizStore = memQuizStore;
        }

        // Seed a sample quiz if none
        if (quizStore.list().isEmpty()) {
            Quiz q = new Quiz(UUID.randomUUID().toString(), "General Knowledge");
            q.addQuestion(new Question("What is the capital of France?", java.util.List.of("Berlin", "London", "Paris", "Rome"), 2));
            q.addQuestion(new Question("Which planet is known as the Red Planet?", java.util.List.of("Earth", "Mars", "Jupiter", "Saturn"), 1));
            quizStore.save(q);
        }

        frame = new JFrame("Online Quiz Application");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setSize(800, 600);
        frame.setLocationRelativeTo(null);

    // (login will be performed after the UI is constructed so role-based UI can be applied)

        // Top toolbar with user info and actions
        JPanel topBar = new JPanel(new BorderLayout());
        JPanel leftTop = new JPanel(new FlowLayout(FlowLayout.LEFT));
    userLabel = new JLabel("User: " + username);
    leftTop.add(userLabel);
        JButton logoutBtn = new JButton("Logout");
        logoutBtn.addActionListener(e -> {
            int conf = JOptionPane.showConfirmDialog(frame, "Are you sure you want to logout?", "Confirm logout", JOptionPane.YES_NO_OPTION);
            if (conf != JOptionPane.YES_OPTION) return;
            // allow re-login; do not clear isAdmin here — showLoginDialog will set it appropriately
            showLoginDialog();
            userLabel.setText("User: " + username);
            applyRoleUi();
            refreshQuizzes();
            refreshAttempts();
            statusLabel.setText("Logged in as " + username);
        });
        leftTop.add(logoutBtn);
        topBar.add(leftTop, BorderLayout.WEST);

        JPanel rightTop = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        feedbackBtn = new JButton("Feedback Submissions");
        feedbackBtn.setVisible(false);
        feedbackBtn.addActionListener(e -> {
            java.util.List<com.quizapp.model.Feedback> all = fileFeedbackStore.listAll();
            StringBuilder sb = new StringBuilder();
            for (com.quizapp.model.Feedback f : all) {
                sb.append("---\n");
                sb.append("Time: ").append(f.getTimestamp()).append("\n");
                sb.append("Quiz: ").append(f.getQuizTitle()).append("\n");
                sb.append("User: ").append(f.getUsername()).append("\n");
                sb.append("Message:\n").append(f.getMessage()).append("\n\n");
            }
            if (sb.length() == 0) sb.append("No feedback submissions yet.");
            JTextArea out = new JTextArea(sb.toString()); out.setEditable(false); out.setLineWrap(true); out.setWrapStyleWord(true);
            JScrollPane spOut = new JScrollPane(out); spOut.setPreferredSize(new Dimension(600, 400));
            JOptionPane.showMessageDialog(frame, spOut, "Feedback Submissions", JOptionPane.PLAIN_MESSAGE);
        });
        rightTop.add(feedbackBtn);
    // Admin console quick access (visible only to admin users)
    adminConsoleBtn = new JButton("Admin Console");
    adminConsoleBtn.setVisible(false);
    adminConsoleBtn.addActionListener(e -> showAdminDialog());
    rightTop.add(adminConsoleBtn);
        JButton refreshAll = new JButton("Refresh");
        refreshAll.addActionListener(e -> { refreshQuizzes(); refreshAttempts(); statusLabel.setText("Refreshed"); });
        rightTop.add(refreshAll);
        topBar.add(rightTop, BorderLayout.EAST);

        frame.getContentPane().add(topBar, BorderLayout.NORTH);

        // Build main tabs
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Quizzes", buildQuizzesPanel(userLabel));
        tabs.addTab("Attempts", buildAttemptsPanel());
        tabs.addTab("Leaderboard", buildLeaderboardPanel());

        frame.getContentPane().add(tabs, BorderLayout.CENTER);

        // Status bar
        statusLabel = new JLabel("Ready");
        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBorder(BorderFactory.createEmptyBorder(4,8,4,8));
        statusBar.add(statusLabel, BorderLayout.WEST);
        frame.getContentPane().add(statusBar, BorderLayout.SOUTH);

    // Now that UI components exist, perform login (this will call applyRoleUi())
    showLoginDialog();
    // ensure top label reflects logged-in user
    userLabel.setText("User: " + username);

    frame.setVisible(true);

    refreshQuizzes();
    refreshAttempts();
    }

    private void showLoginDialog() {
        String[] options = new String[]{"User Login", "Admin Login", "Sign up", "Continue as guest", "Cancel"};
        int choice = JOptionPane.showOptionDialog(null,
                "Welcome — choose an action",
                "Login",
                JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE,
                null,
                options,
                options[0]);

        if (choice == 0) { // User Login
            String user = JOptionPane.showInputDialog(frame, "Username:");
            if (user == null) System.exit(0);
            String pass = promptPassword(frame, "Password:");
            if (pass == null) System.exit(0);
            var found = findUserByUsername(user);
            if (found.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "User not found.");
                showLoginDialog();
                return;
            }
            String hashed = hashPassword(found.get().getSalt(), pass);
            if (!hashed.equals(found.get().getPasswordHash())) {
                JOptionPane.showMessageDialog(frame, "Invalid password.");
                showLoginDialog();
                return;
            }
            username = user; isAdmin = false;
        } else if (choice == 1) { // Admin Login
            String user = JOptionPane.showInputDialog(frame, "Admin username:");
            if (user == null) System.exit(0);
            String pass = promptPassword(frame, "Admin password:");
            if (pass == null) System.exit(0);
            var found = findUserByUsername(user);
            if (found.isEmpty()) { JOptionPane.showMessageDialog(frame, "Admin user not found."); showLoginDialog(); return; }
            String hashed = hashPassword(found.get().getSalt(), pass);
            if (!hashed.equals(found.get().getPasswordHash())) { JOptionPane.showMessageDialog(frame, "Invalid password."); showLoginDialog(); return; }
            // Require explicit admin username
            if (!"admin".equals(user)) { JOptionPane.showMessageDialog(frame, "Invalid admin username."); showLoginDialog(); return; }
            username = user; isAdmin = true;
        } else if (choice == 2) { // Sign up
            String user = JOptionPane.showInputDialog(frame, "Choose username:");
            if (user == null) System.exit(0);
            String pass = promptPassword(frame, "Choose password:");
            if (pass == null) System.exit(0);
            if (user.isBlank() || pass.isBlank()) { JOptionPane.showMessageDialog(frame, "Username/password cannot be empty."); showLoginDialog(); return; }
            // Show terms & conditions and require agreement for sign-up (first-time only)
            String terms = "Terms and Conditions:\n\nBy creating an account you agree to the project's acceptable use policy and data storage terms.\n\n" +
                    "- Your username and salted password hash will be stored locally.\n" +
                    "- Do not reuse production passwords.\n\n" +
                    "Please read and agree to these terms to create an account.";
            JTextArea ta = new JTextArea(terms);
            ta.setLineWrap(true); ta.setWrapStyleWord(true); ta.setEditable(false);
            JScrollPane sp = new JScrollPane(ta);
            int agree = JOptionPane.showOptionDialog(frame, sp, "Terms and Conditions", JOptionPane.YES_NO_OPTION, JOptionPane.PLAIN_MESSAGE, null, new String[]{"I Agree", "Decline"}, "Decline");
            if (agree != JOptionPane.YES_OPTION) { JOptionPane.showMessageDialog(frame, "You must agree to the terms to create an account."); showLoginDialog(); return; }
            if (findUserByUsername(user).isPresent()) { JOptionPane.showMessageDialog(frame, "Username already exists."); showLoginDialog(); return; }
            String salt = generateSalt();
            String h = hashPassword(salt, pass);
            com.quizapp.model.User u = new com.quizapp.model.User(user, salt, h);
            boolean okSave = saveUser(u);
            if (!okSave) { JOptionPane.showMessageDialog(frame, "Failed to create account."); System.exit(1); }
            username = user; isAdmin = false;
        } else if (choice == 3) {
            username = "anonymous"; isAdmin = false;
        } else {
            System.exit(0);
        }

        applyRoleUi();
    }

    private void applyRoleUi() {
        // toggle main action buttons based on admin flag
        if (addQuestionBtn != null) addQuestionBtn.setVisible(isAdmin);
        if (removeQuestionBtn != null) removeQuestionBtn.setVisible(isAdmin);
        if (editQuestionBtn != null) editQuestionBtn.setVisible(isAdmin);
        if (deleteQuizBtn != null) deleteQuizBtn.setVisible(isAdmin);
    if (editTitleBtn != null) editTitleBtn.setVisible(isAdmin);
        if (editBtn != null) editBtn.setVisible(isAdmin);
        if (takeBtn != null) takeBtn.setVisible(!isAdmin);
        if (feedbackBtn != null) feedbackBtn.setVisible(isAdmin);
        if (adminConsoleBtn != null) adminConsoleBtn.setVisible(isAdmin);
        statusLabel.setText("Logged in as " + username + (isAdmin ? " (admin)" : ""));
    }

    private JPanel buildQuizzesPanel(JLabel userLabel) {
        JPanel container = new JPanel(new BorderLayout());

        // Left: search and list
        JPanel leftCol = new JPanel(new BorderLayout());
        JPanel searchRow = new JPanel(new BorderLayout());
        JTextField searchField = new JTextField();
        searchField.setToolTipText("Search quizzes by title...");
        searchRow.add(searchField, BorderLayout.CENTER);
        JButton clearSearch = new JButton("Clear");
        searchRow.add(clearSearch, BorderLayout.EAST);
        leftCol.add(searchRow, BorderLayout.NORTH);

        quizJList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane listScroll = new JScrollPane(quizJList);
        leftCol.add(listScroll, BorderLayout.CENTER);
        leftCol.setPreferredSize(new Dimension(300, 0));

        // Right: detail card
        JPanel rightCard = new JPanel(new BorderLayout());
        JPanel titleRow = new JPanel(new BorderLayout());
        JLabel titleLabel = new JLabel("Select a quiz");
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 16f));
        titleRow.add(titleLabel, BorderLayout.NORTH);
        rightCard.add(titleRow, BorderLayout.NORTH);

        JTextArea details = new JTextArea(); details.setEditable(false); details.setLineWrap(true); details.setWrapStyleWord(true);
        rightCard.add(new JScrollPane(details), BorderLayout.CENTER);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    // use instance fields so visibility can be toggled
    takeBtn = new JButton("Take Quiz");
    editBtn = new JButton("Create Quiz");
    addQuestionBtn = new JButton("Add Question");
    removeQuestionBtn = new JButton("Remove Question");
    editQuestionBtn = new JButton("Edit Question");
    deleteQuizBtn = new JButton("Delete Quiz");
    editTitleBtn = new JButton("Edit Title");
    JButton refresh = new JButton("Refresh List");
    actions.add(addQuestionBtn); actions.add(removeQuestionBtn); actions.add(editQuestionBtn); actions.add(editTitleBtn); actions.add(deleteQuizBtn); actions.add(editBtn); actions.add(refresh); actions.add(takeBtn);
        rightCard.add(actions, BorderLayout.SOUTH);

        // Split pane
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftCol, rightCard);
        split.setDividerLocation(300);
        container.add(split, BorderLayout.CENTER);

        // Status label update when selection changes
        quizJList.addListSelectionListener(e -> {
            Quiz q = quizJList.getSelectedValue();
            if (q == null) {
                titleLabel.setText("Select a quiz");
                details.setText("");
            } else {
                titleLabel.setText(q.getTitle());
                StringBuilder sb = new StringBuilder();
                int i = 1;
                for (Question qu : q.getQuestions()) sb.append(i++).append(") ").append(qu.getTitle()).append("\n");
                details.setText(sb.toString());
                statusLabel.setText("Selected: " + q.getTitle());
            }
        });

        // Search handling
        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            private void filter() {
                String term = searchField.getText().trim().toLowerCase();
                quizListModel.clear();
                for (Quiz q : quizStore.list()) if (term.isEmpty() || q.getTitle().toLowerCase().contains(term)) quizListModel.addElement(q);
            }
        });
        clearSearch.addActionListener(a -> { searchField.setText(""); statusLabel.setText("Search cleared"); });

    // Button actions
    takeBtn.addActionListener(a -> { Quiz q = quizJList.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(frame, "Select a quiz first."); return; } takeQuiz(q); refreshAttempts(); statusLabel.setText("Completed quiz: " + q.getTitle()); });
        refresh.addActionListener(a -> { refreshQuizzes(); statusLabel.setText("Quiz list refreshed"); });
        // Create quiz (admin)
        editBtn.addActionListener(a -> {
            if (!isAdmin) { JOptionPane.showMessageDialog(frame, "Admin create is available for admin users only."); return; }
            String title = JOptionPane.showInputDialog(frame, "New quiz title:"); if (title == null || title.isBlank()) return;
            AdminManager admin = new AdminManager(quizStore); Quiz created = admin.createQuiz(title, null);
            refreshQuizzes();
            statusLabel.setText("Created quiz: " + created.getTitle());
        });

        // Edit selected question (admin)
        editQuestionBtn.addActionListener(a -> {
            if (!isAdmin) { JOptionPane.showMessageDialog(frame, "Only admin can edit questions."); return; }
            Quiz q = quizJList.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(frame, "Select a quiz first."); return; }
            if (q.size() == 0) { JOptionPane.showMessageDialog(frame, "Selected quiz has no questions to edit."); return; }
            String[] titles = new String[q.size()];
            for (int i = 0; i < q.size(); i++) titles[i] = (i+1) + ") " + q.getQuestions().get(i).getTitle();
            JComboBox<String> combo = new JComboBox<>(titles);
            int ok = JOptionPane.showConfirmDialog(frame, combo, "Select question to edit", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) return;
            int sel = combo.getSelectedIndex(); if (sel < 0 || sel >= q.size()) { JOptionPane.showMessageDialog(frame, "Invalid selection"); return; }
            Question orig = q.getQuestions().get(sel);
            // Build edit panel
            JPanel panel = new JPanel(new BorderLayout());
            JTextField qt = new JTextField(orig.getTitle()); panel.add(new JLabel("Question title:"), BorderLayout.NORTH); panel.add(qt, BorderLayout.CENTER);
            // options list
            JPanel optsPanel = new JPanel(new GridLayout(0,1)); java.util.List<JTextField> optFields = new ArrayList<>();
            for (String o : orig.getOptions()) { JTextField of = new JTextField(o); optFields.add(of); optsPanel.add(of); }
            JButton addOpt = new JButton("Add option"); addOpt.addActionListener(ev -> { JTextField nf = new JTextField(); optFields.add(nf); optsPanel.add(nf); optsPanel.revalidate(); optsPanel.repaint(); });
            JPanel south = new JPanel(new BorderLayout()); south.add(new JScrollPane(optsPanel), BorderLayout.CENTER); south.add(addOpt, BorderLayout.SOUTH);
            panel.add(south, BorderLayout.SOUTH);
            int res2 = JOptionPane.showConfirmDialog(frame, panel, "Edit question", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res2 != JOptionPane.OK_OPTION) return;
            java.util.List<String> newOpts = new ArrayList<>(); for (JTextField tf : optFields) newOpts.add(tf.getText());
            // choose correct indices via checkboxes
            JPanel chkPanel = new JPanel(new GridLayout(0,1)); java.util.List<JCheckBox> boxes = new ArrayList<>();
            for (int i = 0; i < newOpts.size(); i++) { JCheckBox cb = new JCheckBox((i+1)+") "+newOpts.get(i)); if (orig.getCorrectIndices().contains(i)) cb.setSelected(true); boxes.add(cb); chkPanel.add(cb); }
            int res3 = JOptionPane.showConfirmDialog(frame, new JScrollPane(chkPanel), "Select correct options", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res3 != JOptionPane.OK_OPTION) return;
            Set<Integer> correct = new HashSet<>(); for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isSelected()) correct.add(i);
            if (correct.isEmpty()) { JOptionPane.showMessageDialog(frame, "Select at least one correct option"); return; }
            // apply changes
            Question updated = new Question(qt.getText(), newOpts, correct);
            q.setQuestion(sel, updated);
            // persist
            AdminManager admin = new AdminManager(quizStore); admin.addQuestion(q.getId(), updated); // add will append then save; however we need to replace - use save
            admin.updateQuizTitle(q.getId(), q.getTitle());
            // Because AdminManager.addQuestion appends a new question, we need to ensure we replaced existing question: instead, save quiz directly
            quizStore.save(q);
            refreshQuizzes(); statusLabel.setText("Edited question " + (sel+1) + " in " + q.getTitle());
        });

        // Add question inline (only admin)
        addQuestionBtn.addActionListener(a -> {
            if (!isAdmin) { JOptionPane.showMessageDialog(frame, "Only admin can add questions."); return; }
            Quiz q = quizJList.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(frame, "Select a quiz first."); return; }
            String qtitle = JOptionPane.showInputDialog(frame, "Question title:"); if (qtitle == null || qtitle.isBlank()) return;
            int optCount = 0; try { String s = JOptionPane.showInputDialog(frame, "How many options? (min 2):", "4"); if (s == null) return; optCount = Math.max(0, Integer.parseInt(s.trim())); } catch (Exception ex) { JOptionPane.showMessageDialog(frame, "Invalid number"); return; }
            if (optCount < 2) { JOptionPane.showMessageDialog(frame, "Need at least 2 options"); return; }
            java.util.List<String> opts = new ArrayList<>();
            for (int i = 1; i <= optCount; i++) { String o = JOptionPane.showInputDialog(frame, "Option " + i + ":"); if (o == null) return; if (o.isBlank()) { JOptionPane.showMessageDialog(frame, "Option cannot be empty"); i--; continue; } opts.add(o); }
            JPanel chkPanel = new JPanel(new GridLayout(0, 1)); java.util.List<JCheckBox> boxes = new ArrayList<>(); for (int i = 0; i < opts.size(); i++) { JCheckBox cb = new JCheckBox((i+1) + ") " + opts.get(i)); boxes.add(cb); chkPanel.add(cb); }
            int res = JOptionPane.showConfirmDialog(frame, new JScrollPane(chkPanel), "Select correct options (check one or more)", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res != JOptionPane.OK_OPTION) return;
            Set<Integer> correct = new HashSet<>(); for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isSelected()) correct.add(i);
            if (correct.isEmpty()) { JOptionPane.showMessageDialog(frame, "Select at least one correct option"); return; }
            Question qq = new Question(qtitle, opts, correct);
            try { AdminManager admin = new AdminManager(quizStore); admin.addQuestion(q.getId(), qq); } catch (Exception ex) { JOptionPane.showMessageDialog(frame, "Failed to add question: " + ex.getMessage()); return; }
            refreshQuizzes(); statusLabel.setText("Question added to " + q.getTitle());
        });

        // Remove question inline (only admin)
        removeQuestionBtn.addActionListener(a -> {
            if (!isAdmin) { JOptionPane.showMessageDialog(frame, "Only admin can remove questions."); return; }
            Quiz q = quizJList.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(frame, "Select a quiz first."); return; }
            if (q.size() == 0) { JOptionPane.showMessageDialog(frame, "Quiz has no questions to remove"); return; }
            String[] titles = new String[q.size()]; for (int i = 0; i < q.size(); i++) titles[i] = (i+1) + ") " + q.getQuestions().get(i).getTitle();
            JComboBox<String> combo = new JComboBox<>(titles);
            int ok = JOptionPane.showConfirmDialog(frame, combo, "Select question to remove", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) return;
            int sel = combo.getSelectedIndex(); if (sel < 0 || sel >= q.size()) { JOptionPane.showMessageDialog(frame, "Invalid selection"); return; }
            try { AdminManager admin = new AdminManager(quizStore); admin.removeQuestion(q.getId(), sel); } catch (Exception ex) { JOptionPane.showMessageDialog(frame, "Failed to remove question: " + ex.getMessage()); return; }
            refreshQuizzes(); statusLabel.setText("Question removed from " + q.getTitle());
        });

        // Delete quiz (admin)
        deleteQuizBtn.addActionListener(a -> {
            if (!isAdmin) { JOptionPane.showMessageDialog(frame, "Only admin can delete quizzes."); return; }
            Quiz q = quizJList.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(frame, "Select a quiz first."); return; }
            int ok = JOptionPane.showConfirmDialog(frame, "Delete quiz '" + q.getTitle() + "'?", "Confirm", JOptionPane.YES_NO_OPTION);
            if (ok != JOptionPane.YES_OPTION) return;
            try { AdminManager admin = new AdminManager(quizStore); admin.deleteQuiz(q.getId()); } catch (Exception ex) { JOptionPane.showMessageDialog(frame, "Failed to delete quiz: " + ex.getMessage()); return; }
            refreshQuizzes(); statusLabel.setText("Deleted quiz " + q.getTitle());
        });

        // Edit quiz title (admin)
        editTitleBtn.addActionListener(a -> {
            if (!isAdmin) { JOptionPane.showMessageDialog(frame, "Only admin can edit quiz titles."); return; }
            Quiz q = quizJList.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(frame, "Select a quiz first."); return; }
            String nt = JOptionPane.showInputDialog(frame, "New title:", q.getTitle()); if (nt == null || nt.isBlank()) return;
            try { AdminManager admin = new AdminManager(quizStore); admin.updateQuizTitle(q.getId(), nt); } catch (Exception ex) { JOptionPane.showMessageDialog(frame, "Failed to update title: " + ex.getMessage()); return; }
            refreshQuizzes(); statusLabel.setText("Updated quiz title to " + nt);
        });

        return container;
    }

    private JPanel buildAttemptsPanel() {
        JPanel p = new JPanel(new BorderLayout());
        attemptsTable.setFillsViewportHeight(true);
        attemptsTable.setAutoCreateRowSorter(true);
        JScrollPane sp = new JScrollPane(attemptsTable);
        p.add(sp, BorderLayout.CENTER);
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> refreshAttempts());
        p.add(refresh, BorderLayout.SOUTH);
        return p;
    }

    private JPanel buildLeaderboardPanel() {
        JPanel p = new JPanel(new BorderLayout());
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JComboBox<Quiz> combo = new JComboBox<>();
        for (Quiz q : quizStore.list()) combo.addItem(q);
        top.add(new JLabel("Quiz:"));
        top.add(combo);
        JButton show = new JButton("Show Top");
        top.add(show);
        p.add(top, BorderLayout.NORTH);

        JTextArea out = new JTextArea(); out.setEditable(false);
        p.add(new JScrollPane(out), BorderLayout.CENTER);

        show.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                Quiz q = (Quiz) combo.getSelectedItem();
                if (q == null) return;
                var attempts = listAttempts();
                Leaderboard lb = new Leaderboard(attempts);
                StringBuilder sb = new StringBuilder();
                sb.append("Top 5 by best single-attempt score:\n");
                for (var en : lb.topByBestScore(q.getId(), 5)) sb.append(en.getUsername()).append(" - ").append(en.getScore()).append("\n");
                sb.append("\nTop 5 by average percentage:\n");
                for (var en : lb.topByAverage(q.getId(), 5)) sb.append(en.getUsername()).append(" - ").append(String.format("%.2f%%", en.getAvg())).append("\n");
                sb.append("\nTop 5 by total score (sum of correct answers):\n");
                for (var en : lb.topByTotalScore(q.getId(), 5)) sb.append(en.getUsername()).append(" - ").append(en.getScore()).append("\n");
                out.setText(sb.toString());
            }
        });

        return p;
    }

    private void takeQuiz(Quiz q) {
        // Work on a copy to allow modifications
        Quiz temp = new Quiz(q.getId() + "-session", q.getTitle());
        for (Question t : q.getQuestions()) temp.addQuestion(t);
        QuizManager mgr = new QuizManager(temp);

        java.util.List<Set<Integer>> answers = new ArrayList<>();
        // Ask per-question time limit in seconds (0 = no limit)
        int perQuestionSeconds = 0;
        try {
            String s = JOptionPane.showInputDialog(frame, "Seconds per question (0 = no limit):", "30");
            if (s != null && !s.isBlank()) perQuestionSeconds = Math.max(0, Integer.parseInt(s.trim()));
        } catch (Exception ex) {
            perQuestionSeconds = 0;
        }

        int i = 0;
        for (Question qu : temp.getQuestions()) {
            i++;
            // Question text: use a wrapped, non-editable JTextArea so long text wraps nicely
            JPanel panel = new JPanel(new BorderLayout());
            JTextArea questionText = new JTextArea(qu.getTitle());
            questionText.setLineWrap(true);
            questionText.setWrapStyleWord(true);
            questionText.setEditable(false);
            questionText.setFocusable(false);
            questionText.setOpaque(false);
            questionText.setFont(questionText.getFont().deriveFont(Font.BOLD, 14f));
            questionText.setBorder(new EmptyBorder(8,8,8,8));
            panel.add(questionText, BorderLayout.NORTH);

            java.util.List<String> opts = qu.getOptions();
            boolean multi = qu.getCorrectIndices().size() > 1;

            // Options: vertical BoxLayout with left alignment and larger font to avoid clipping
            JPanel optsPanel = new JPanel();
            optsPanel.setLayout(new BoxLayout(optsPanel, BoxLayout.Y_AXIS));
            optsPanel.setBorder(new EmptyBorder(6,12,6,12));
            java.util.List<AbstractButton> btns = new ArrayList<>();
            ButtonGroup bg = new ButtonGroup();
            for (int idx = 0; idx < opts.size(); idx++) {
                AbstractButton b;
                if (multi) {
                    JCheckBox cb = new JCheckBox(opts.get(idx));
                    b = cb;
                } else {
                    JRadioButton rb = new JRadioButton(opts.get(idx));
                    bg.add(rb);
                    b = rb;
                }
                b.putClientProperty("idx", idx);
                b.setAlignmentX(Component.LEFT_ALIGNMENT);
                b.setFont(b.getFont().deriveFont(Font.PLAIN, 13f));
                // ensure full width and prevent text clipping
                b.setMaximumSize(new Dimension(Integer.MAX_VALUE, b.getPreferredSize().height + 6));
                btns.add(b);
                optsPanel.add(b);
                optsPanel.add(Box.createRigidArea(new Dimension(0,6)));
            }

            // Put options inside a scroll pane so dialogs don't grow too tall on small screens
            JScrollPane optsScroll = new JScrollPane(optsPanel, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            optsScroll.setBorder(BorderFactory.createEmptyBorder());
            optsScroll.setPreferredSize(new Dimension(420, Math.min(220, opts.size() * 34 + 40)));
            panel.add(optsScroll, BorderLayout.CENTER);

            // Timer label (visible only when perQuestionSeconds > 0)
            JLabel timerLabel = new JLabel("");
            timerLabel.setHorizontalAlignment(SwingConstants.CENTER);
            timerLabel.setFont(timerLabel.getFont().deriveFont(Font.BOLD, 13f));
            timerLabel.setBorder(BorderFactory.createEmptyBorder(6,6,6,6));

            // Wrap the question panel and timer into a single message panel so the option pane's buttons remain visible and layout is stable
            JPanel messagePanel = new JPanel(new BorderLayout());
            messagePanel.setBorder(new EmptyBorder(8,8,8,8));
            messagePanel.add(panel, BorderLayout.CENTER);
            if (perQuestionSeconds > 0) messagePanel.add(timerLabel, BorderLayout.SOUTH);

            // We'll create a custom modal dialog with persistent timer per question so the timer does not restart
            final AtomicReference<Set<Integer>> selectedRef = new AtomicReference<>(null);
            final boolean[] timedOut = {false};
            final boolean[] cancelled = {false};

            // remaining seconds (shared across attempts to re-show dialog)
            final int[] remaining = { perQuestionSeconds };

            // Create dialog components
            JDialog dialog = new JDialog(frame, "Question " + i, true);
            dialog.getContentPane().setLayout(new BorderLayout());
            dialog.getContentPane().add(messagePanel, BorderLayout.CENTER);

            JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.CENTER));
            JButton okBtn = new JButton("OK");
            JButton cancelBtn = new JButton("Cancel");
            okBtn.setPreferredSize(new Dimension(96, 30));
            cancelBtn.setPreferredSize(new Dimension(96, 30));
            buttonRow.add(okBtn); buttonRow.add(cancelBtn);
            dialog.getContentPane().add(buttonRow, BorderLayout.SOUTH);

            // Disable copy (Ctrl+C) on this dialog
            dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_C, InputEvent.CTRL_DOWN_MASK), "none");
            dialog.getRootPane().getActionMap().put("none", new AbstractAction() { public void actionPerformed(ActionEvent e) { /* consume */ } });

            // Remove transfer handlers to reduce clipboard copying
            messagePanel.setTransferHandler(null);
            for (Component comp : messagePanel.getComponents()) if (comp instanceof JComponent) ((JComponent)comp).setTransferHandler(null);

            // Timer
            final javax.swing.Timer swingTimer = (perQuestionSeconds > 0) ? new javax.swing.Timer(1000, null) : null;
            if (swingTimer != null) {
                timerLabel.setText("Time left: " + remaining[0] + "s");
                swingTimer.addActionListener(ev -> {
                    remaining[0] = Math.max(0, remaining[0] - 1);
                    timerLabel.setText("Time left: " + remaining[0] + "s");
                    // highlight near-expiry
                    if (remaining[0] <= 5) timerLabel.setForeground(Color.RED); else timerLabel.setForeground(Color.DARK_GRAY);
                    if (remaining[0] <= 0) {
                        timedOut[0] = true;
                        swingTimer.stop();
                        dialog.setVisible(false);
                    }
                });
                swingTimer.setInitialDelay(0);
                swingTimer.start();
            }

            // OK action — validate selection but do not restart timer
            okBtn.addActionListener(ev -> {
                Set<Integer> sel = new HashSet<>();
                for (AbstractButton b : btns) if (b.isSelected()) sel.add((Integer) b.getClientProperty("idx"));
                if (sel.isEmpty()) {
                    JOptionPane.showMessageDialog(dialog, "Please select an option before clicking OK.");
                    return; // keep dialog open and timer running
                }
                selectedRef.set(sel);
                dialog.setVisible(false);
            });

            // Cancel action — confirm
            cancelBtn.addActionListener(ev -> {
                int conf = JOptionPane.showConfirmDialog(dialog, "Are you sure you want to quit the quiz?", "Confirm quit", JOptionPane.YES_NO_OPTION);
                if (conf == JOptionPane.YES_OPTION) {
                    cancelled[0] = true;
                    dialog.setVisible(false);
                }
                // else do nothing, dialog stays open and timer continues
            });

            dialog.pack();
            // Ensure minimum width so long option labels don't wrap in awkward places
            dialog.setMinimumSize(new Dimension(460, 220));
            dialog.setLocationRelativeTo(frame);
            dialog.setResizable(false);
            // Make OK the default button for quicker UX
            dialog.getRootPane().setDefaultButton(okBtn);
            dialog.setVisible(true);

            if (swingTimer != null && swingTimer.isRunning()) swingTimer.stop();

            if (timedOut[0]) {
                JOptionPane.showMessageDialog(frame, "Time expired — no option selected for this question.");
                answers.add(new HashSet<>());
                continue; // next question
            }
            if (cancelled[0]) { JOptionPane.showMessageDialog(frame, "Quiz cancelled."); return; }
            if (selectedRef.get() == null) {
                // No selection and not cancelled/timed out — this shouldn't happen, but protect
                JOptionPane.showMessageDialog(frame, "No selection made; moving on.");
                answers.add(new HashSet<>());
                continue;
            }
            Set<Integer> sel = selectedRef.get();
            boolean correct = qu.isCorrect(sel);
            if (correct) JOptionPane.showMessageDialog(frame, "Correct!"); else JOptionPane.showMessageDialog(frame, "Incorrect. Correct: " + formatCorrect(qu));
            answers.add(sel);
        }

        QuizManager.Result result = mgr.evaluate(answers);
        JOptionPane.showMessageDialog(frame, String.format("Final results: %d / %d\nScore: %.2f%%", result.getCorrectCount(), result.getTotal(), result.getPercent()));
    Attempt a = new Attempt(q.getId(), q.getTitle(), username == null || username.isBlank() ? "anonymous" : username, result.getCorrectCount(), result.getTotal());
    saveAttempt(a);
    // Require feedback submission after completing the quiz
    requireFeedbackSubmission(a);
    }

    // Force user to submit feedback after completing an attempt. The feedback is mandatory before continuing.
    private void requireFeedbackSubmission(Attempt attempt) {
        String uname = username == null || username.isBlank() ? "anonymous" : username;
        while (true) {
            JTextArea ta = new JTextArea(6, 40);
            ta.setLineWrap(true); ta.setWrapStyleWord(true);
            JScrollPane sp = new JScrollPane(ta);
            int res = JOptionPane.showConfirmDialog(frame, sp, "Please provide feedback for the quiz (required):\nQuiz: " + attempt.getQuizTitle(), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res != JOptionPane.OK_OPTION) {
                int conf = JOptionPane.showConfirmDialog(frame, "Feedback is required to continue. Do you want to cancel the quiz result?", "Feedback required", JOptionPane.YES_NO_OPTION);
                if (conf == JOptionPane.YES_OPTION) {
                    statusLabel.setText("Feedback declined; attempt will be kept but feedback not recorded");
                    return;
                } else {
                    continue; // re-show feedback prompt
                }
            }
            String msg = ta.getText();
            if (msg == null || msg.isBlank()) {
                JOptionPane.showMessageDialog(frame, "Feedback cannot be empty. Please enter your feedback.");
                continue;
            }
            com.quizapp.model.Feedback f = new com.quizapp.model.Feedback(attempt.getId(), attempt.getQuizId(), attempt.getQuizTitle(), uname, msg);
            // persist
            try { fileFeedbackStore.save(f); if (dbAttemptStore != null) { /* DB-backed feedback not implemented */ } } catch (Exception ex) { System.err.println("Failed to save feedback: " + ex.getMessage()); }
            statusLabel.setText("Feedback submitted. Thank you!");
            return;
        }
    }

    private String formatCorrect(Question q) {
        StringBuilder sb = new StringBuilder();
        java.util.List<String> opts = q.getOptions();
        for (Integer i : q.getCorrectIndices()) {
            if (sb.length() > 0) sb.append(", ");
            int display = i + 1;
            String text = i >= 0 && i < opts.size() ? opts.get(i) : "(invalid)";
            sb.append(display).append(") ").append(text);
        }
        return sb.toString();
    }

    private void refreshQuizzes() {
        quizListModel.clear();
        for (Quiz q : quizStore.list()) quizListModel.addElement(q);
    }

    private void refreshAttempts() {
        // populate table model
        attemptsTableModel.setRowCount(0);
        java.util.List<Attempt> all = listAttempts();
        for (Attempt a : all) {
            if (!isAdmin) {
                String uname = username == null || username.isBlank() ? "anonymous" : username;
                if (!Objects.equals(uname, a.getUsername())) continue;
            }
            attemptsTableModel.addRow(new Object[]{ a.getTimestamp().toString(), a.getQuizTitle(), a.getUsername(), a.getCorrect(), a.getTotal(), String.format("%.2f", a.getPercent()) });
        }
    }

    // Helper routing methods to use DB-backed stores when available, otherwise file-backed ones
    private java.util.Optional<com.quizapp.model.User> findUserByUsername(String username) {
        if (dbUserStore != null) return dbUserStore.findByUsername(username);
        return fileUserStore.findByUsername(username);
    }

    private String generateSalt() {
        if (dbUserStore != null) return dbUserStore.generateSalt();
        return fileUserStore.generateSalt();
    }

    private String hashPassword(String salt, String password) {
        if (dbUserStore != null) return dbUserStore.hashPassword(salt, password);
        return fileUserStore.hashPassword(salt, password);
    }

    private boolean saveUser(com.quizapp.model.User u) {
        if (dbUserStore != null) return dbUserStore.save(u);
        return fileUserStore.save(u);
    }

    private java.util.List<Attempt> listAttempts() {
        if (dbAttemptStore != null) return dbAttemptStore.listAll();
        return fileAttemptStore.listAll();
    }

    private void saveAttempt(Attempt a) {
        if (dbAttemptStore != null) dbAttemptStore.save(a); else fileAttemptStore.save(a);
    }

    private void showAdminDialog() {
        AdminManager admin = new AdminManager(quizStore);
        JDialog dlg = new JDialog(frame, "Admin Console", true);
        dlg.setSize(600, 400);
        dlg.setLocationRelativeTo(frame);
        JPanel p = new JPanel(new BorderLayout());

        DefaultListModel<Quiz> model = new DefaultListModel<>();
        for (Quiz q : quizStore.list()) model.addElement(q);
        JList<Quiz> list = new JList<>(model);
        JScrollPane sp = new JScrollPane(list);
        sp.setPreferredSize(new Dimension(250, 0));
        p.add(sp, BorderLayout.WEST);

        JPanel right = new JPanel(new BorderLayout());
        JTextArea info = new JTextArea(); info.setEditable(false);
        right.add(new JScrollPane(info), BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton create = new JButton("Create Quiz");
        JButton editTitle = new JButton("Edit Title");
        JButton delete = new JButton("Delete Quiz");
        JButton addQ = new JButton("Add Question");
        JButton removeQ = new JButton("Remove Question");
    JButton viewFeedback = new JButton("Feedback Submissions");
        btns.add(create); btns.add(editTitle); btns.add(delete); btns.add(addQ); btns.add(removeQ);
    btns.add(viewFeedback);
        right.add(btns, BorderLayout.SOUTH);

        p.add(right, BorderLayout.CENTER);

        // helper to refresh the admin list model and optionally select a quiz by id
        Runnable refreshModel = () -> {
            String selId = null;
            Quiz sel = list.getSelectedValue();
            if (sel != null) selId = sel.getId();
            model.clear();
            for (Quiz z : quizStore.list()) model.addElement(z);
            if (selId != null) {
                for (int i = 0; i < model.getSize(); i++) {
                    if (model.get(i).getId().equals(selId)) { list.setSelectedIndex(i); break; }
                }
            }
        };

        list.addListSelectionListener(e -> {
            Quiz q = list.getSelectedValue();
            if (q == null) { info.setText(""); return; }
            StringBuilder sb = new StringBuilder();
            sb.append(q.getId()).append(" - ").append(q.getTitle()).append("\n\n");
            int i = 1; for (Question qq : q.getQuestions()) sb.append(i++).append(") ").append(qq.getTitle()).append("\n");
            info.setText(sb.toString());
        });

        create.addActionListener(ev -> {
            String title = JOptionPane.showInputDialog(dlg, "Title:");
            if (title == null || title.isBlank()) return;
            Quiz created = admin.createQuiz(title, null);
            // refresh model and select created
            refreshModel.run();
            for (int i = 0; i < model.getSize(); i++) if (model.get(i).getId().equals(created.getId())) { list.setSelectedIndex(i); break; }
            refreshQuizzes();
        });

        editTitle.addActionListener(ev -> {
            Quiz q = list.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(dlg, "Select a quiz"); return; }
            String oldTitle = q.getTitle();
            String nt = JOptionPane.showInputDialog(dlg, "New title:", oldTitle); if (nt == null || nt.isBlank()) return;
            admin.updateQuizTitle(q.getId(), nt);
            // refresh and re-select
            refreshModel.run();
            for (int i = 0; i < model.getSize(); i++) if (model.get(i).getId().equals(q.getId())) { list.setSelectedIndex(i); break; }
            Quiz updated = admin.get(q.getId());
            if (updated != null) {
                StringBuilder sb = new StringBuilder();
                sb.append(updated.getId()).append(" - ").append(updated.getTitle()).append("\n\n");
                int i = 1; for (Question qq : updated.getQuestions()) sb.append(i++).append(") ").append(qq.getTitle()).append("\n");
                info.setText(sb.toString());
            }
            refreshQuizzes();
        });

        delete.addActionListener(ev -> {
            Quiz q = list.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(dlg, "Select a quiz"); return; }
            int ok = JOptionPane.showConfirmDialog(dlg, "Delete quiz?", "Confirm", JOptionPane.YES_NO_OPTION);
            if (ok != JOptionPane.YES_OPTION) return;
            admin.deleteQuiz(q.getId());
            refreshModel.run();
            info.setText("");
            refreshQuizzes();
        });

        addQ.addActionListener(ev -> {
            Quiz q = list.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(dlg, "Select a quiz"); return; }
            String qtitle = JOptionPane.showInputDialog(dlg, "Question title:"); if (qtitle == null || qtitle.isBlank()) return;
            int optCount = 0;
            try {
                String s = JOptionPane.showInputDialog(dlg, "How many options? (min 2):", "4"); if (s == null) return; optCount = Math.max(0, Integer.parseInt(s.trim()));
            } catch (Exception ex) { JOptionPane.showMessageDialog(dlg, "Invalid number"); return; }
            if (optCount < 2) { JOptionPane.showMessageDialog(dlg, "Need at least 2 options"); return; }
            java.util.List<String> opts = new ArrayList<>();
            for (int i = 1; i <= optCount; i++) {
                String o = JOptionPane.showInputDialog(dlg, "Option " + i + ":"); if (o == null) return; if (o.isBlank()) { JOptionPane.showMessageDialog(dlg, "Option cannot be empty"); i--; continue; } opts.add(o);
            }
            // pick correct options using checkboxes
            JPanel chkPanel = new JPanel(new GridLayout(0, 1));
            java.util.List<JCheckBox> boxes = new ArrayList<>();
            for (int i = 0; i < opts.size(); i++) { JCheckBox cb = new JCheckBox((i+1) + ") " + opts.get(i)); boxes.add(cb); chkPanel.add(cb); }
            int res = JOptionPane.showConfirmDialog(dlg, new JScrollPane(chkPanel), "Select correct options (check one or more)", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res != JOptionPane.OK_OPTION) return;
            Set<Integer> correct = new HashSet<>();
            for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isSelected()) correct.add(i);
            if (correct.isEmpty()) { JOptionPane.showMessageDialog(dlg, "Select at least one correct option"); return; }
            Question qq = new Question(qtitle, opts, correct);
            try {
                admin.addQuestion(q.getId(), qq);
            } catch (Exception ex) { JOptionPane.showMessageDialog(dlg, "Failed to add question: " + ex.getMessage()); return; }
            // refresh model and re-select to show updated questions
            refreshModel.run();
            for (int i = 0; i < model.getSize(); i++) if (model.get(i).getId().equals(q.getId())) { list.setSelectedIndex(i); break; }
            Quiz updated = admin.get(q.getId());
            if (updated != null) info.setText(buildQuizInfo(updated));
            refreshQuizzes();
        });

        removeQ.addActionListener(ev -> {
            Quiz q = list.getSelectedValue(); if (q == null) { JOptionPane.showMessageDialog(dlg, "Select a quiz"); return; }
            if (q.size() == 0) { JOptionPane.showMessageDialog(dlg, "Quiz has no questions to remove"); return; }
            // present a combo box of questions
            String[] titles = new String[q.size()];
            for (int i = 0; i < q.size(); i++) titles[i] = (i+1) + ") " + q.getQuestions().get(i).getTitle();
            JComboBox<String> combo = new JComboBox<>(titles);
            int ok = JOptionPane.showConfirmDialog(dlg, combo, "Select question to remove", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) return;
            int sel = combo.getSelectedIndex();
            if (sel < 0 || sel >= q.size()) { JOptionPane.showMessageDialog(dlg, "Invalid selection"); return; }
            try {
                admin.removeQuestion(q.getId(), sel);
            } catch (Exception ex) { JOptionPane.showMessageDialog(dlg, "Failed to remove question: " + ex.getMessage()); return; }
            refreshModel.run();
            for (int i = 0; i < model.getSize(); i++) if (model.get(i).getId().equals(q.getId())) { list.setSelectedIndex(i); break; }
            Quiz updated = admin.get(q.getId());
            if (updated != null) info.setText(buildQuizInfo(updated));
            refreshQuizzes();
        });

        dlg.getContentPane().add(p);
        dlg.setVisible(true);

        // Feedback view action (admin-only)
        viewFeedback.addActionListener(ev -> {
            java.util.List<com.quizapp.model.Feedback> all = fileFeedbackStore.listAll();
            StringBuilder sb = new StringBuilder();
            for (com.quizapp.model.Feedback f : all) {
                sb.append("---\n");
                sb.append("Time: ").append(f.getTimestamp()).append("\n");
                sb.append("Quiz: ").append(f.getQuizTitle()).append("\n");
                sb.append("User: ").append(f.getUsername()).append("\n");
                sb.append("Message:\n").append(f.getMessage()).append("\n\n");
            }
            if (sb.length() == 0) sb.append("No feedback submissions yet.");
            JTextArea out = new JTextArea(sb.toString()); out.setEditable(false); out.setLineWrap(true); out.setWrapStyleWord(true);
            JScrollPane spOut = new JScrollPane(out); spOut.setPreferredSize(new Dimension(600, 400));
            JOptionPane.showMessageDialog(dlg, spOut, "Feedback Submissions", JOptionPane.PLAIN_MESSAGE);
        });
    }

    private String buildQuizInfo(Quiz q) {
        if (q == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(q.getId()).append(" - ").append(q.getTitle()).append("\n\n");
        int i = 1; for (Question qq : q.getQuestions()) sb.append(i++).append(") ").append(qq.getTitle()).append("\n");
        return sb.toString();
    }

    // Helper to prompt for a password with a show/hide (eye) toggle button.
    private String promptPassword(Component parent, String title) {
        JPasswordField pf = new JPasswordField(20);
    // capture default echo char (may be 0 on some LAFs) — make final for lambda capture
    final char defaultEcho = (pf.getEchoChar() == 0) ? '*' : pf.getEchoChar();

        JButton eyeBtn = new JButton("\uD83D\uDC41"); // eye emoji as a simple icon
        eyeBtn.setFocusable(false);
        eyeBtn.setToolTipText("Show/Hide password");
        eyeBtn.setMargin(new Insets(2,6,2,6));
        eyeBtn.addActionListener(e -> {
            if (pf.getEchoChar() == 0) {
                pf.setEchoChar(defaultEcho);
            } else {
                pf.setEchoChar((char)0);
            }
        });

        JPanel panel = new JPanel(new BorderLayout(6,6));
        panel.add(pf, BorderLayout.CENTER);
        panel.add(eyeBtn, BorderLayout.EAST);

        int ok = JOptionPane.showConfirmDialog(parent, panel, title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) return null;
        return new String(pf.getPassword());
    }
}
