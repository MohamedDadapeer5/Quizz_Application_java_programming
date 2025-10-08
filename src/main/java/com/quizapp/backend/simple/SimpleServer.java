package com.quizapp.backend.simple;

import com.quizapp.core.*;
import com.quizapp.model.Attempt;
import com.quizapp.model.Question;
import com.quizapp.model.Quiz;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Executors;

/**
 * Lightweight HTTP server for basic REST endpoints so the app can be used without Maven/Spring.
 * Endpoints:
 *  - GET  /api/quizzes
 *  - GET  /api/quizzes/{id}
 *  - POST /api/quizzes/{id}/attempts   (expects simple JSON body with username and answers)
 *  - POST /api/feedback                (expects JSON with attemptId, quizId, quizTitle, username, message)
 */
public class SimpleServer {
    private static final int DEFAULT_PORT = 8081;

    public static void main(String[] args) throws Exception {
        int port = DEFAULT_PORT;
        if (args != null && args.length > 0) {
            try { port = Integer.parseInt(args[0]); } catch (Exception ignored) {}
        }
        Database database = new Database(Path.of("data", "quiz.db"));
    // User store not required for this lightweight server (kept in core for other apps)
        QuizStore memQuizStore = new QuizStore();
        AttemptStore fileAttemptStore = new AttemptStore(Path.of("data", "attempts.csv"));
        com.quizapp.core.FeedbackStore fileFeedbackStore = new com.quizapp.core.FeedbackStore(Path.of("data", "feedback.csv"));

    DbUserStore dbUserStore = null;
    DbAttemptStore dbAttemptStore = null;
        QuizStore quizStore;
        if (database.isAvailable()) {
            dbUserStore = new DbUserStore(database);
            dbAttemptStore = new DbAttemptStore(database);
            quizStore = new DbQuizStoreAdapter(new DbQuizStore(database));
        } else {
            quizStore = memQuizStore;
        }

        // seed sample quiz if empty
        if (quizStore.list().isEmpty()) {
            Quiz q = new Quiz(UUID.randomUUID().toString(), "General Knowledge");
            q.addQuestion(new Question("What is the capital of France?", List.of("Berlin", "London", "Paris", "Rome"), Set.of(2)));
            q.addQuestion(new Question("Which planet is known as the Red Planet?", List.of("Earth", "Mars", "Jupiter", "Saturn"), Set.of(1)));
            quizStore.save(q);
        }

    // Bind to all interfaces (0.0.0.0) to avoid IPv4/IPv6 localhost resolution issues on Windows
    HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
    // Lightweight auth/session support
    UserStore fileUserStore = new UserStore(Path.of("data", "users.csv"));
    DbUserStore dbUserStoreLocal = dbUserStore; // use the DB-backed store if available
    Map<String,String> sessions = Collections.synchronizedMap(new HashMap<>()); // token -> username

    server.createContext("/api/auth/login", new AuthHandler(fileUserStore, dbUserStoreLocal, sessions));
    server.createContext("/api/auth/signup", new SignupHandler(fileUserStore, dbUserStoreLocal, sessions));

    server.createContext("/api/quizzes", new QuizzesHandler(quizStore));
    // admin endpoints (require token belonging to username 'admin')
    AdminManager adminManager = new AdminManager(quizStore);
    server.createContext("/api/admin/create", new AdminCreateHandler(adminManager, sessions));
    server.createContext("/api/admin/updateTitle", new AdminUpdateTitleHandler(adminManager, sessions));
    server.createContext("/api/admin/delete", new AdminDeleteHandler(adminManager, sessions));
    server.createContext("/api/admin/addQuestion", new AdminAddQuestionHandler(adminManager, sessions));
    server.createContext("/api/admin/removeQuestion", new AdminRemoveQuestionHandler(adminManager, sessions));
        server.createContext("/api/feedback", new FeedbackHandler(fileFeedbackStore));
        server.createContext("/api/quizzes/", new QuizDetailAndAttemptHandler(quizStore, dbAttemptStore, fileAttemptStore));
        server.createContext("/api/attempts", new AttemptsHandler(dbAttemptStore, fileAttemptStore, sessions));
        server.createContext("/api/leaderboard", new LeaderboardHandler(dbAttemptStore, fileAttemptStore));
        // Serve static web assets from /www (maps to project web/ during build)
        server.createContext("/", ex -> {
            try {
                if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; }
                String path = ex.getRequestURI().getPath();
                if ("/".equals(path) || path.isEmpty()) path = "/index.html";
                // map to ./www directory
                Path file = Path.of("www", path.replaceFirst("^/", ""));
                if (!java.nio.file.Files.exists(file) || java.nio.file.Files.isDirectory(file)) {
                    // fallback to small index when file not found
                    String html = "<html><head><title>SimpleServer</title></head><body><h1>Online Quiz SimpleServer</h1><p>Open /api/quizzes for data</p></body></html>";
                    byte[] b = html.getBytes(StandardCharsets.UTF_8);
                    ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                    ex.sendResponseHeaders(200, b.length);
                    try (OutputStream os = ex.getResponseBody()) { os.write(b); }
                    return;
                }
                String ct = "application/octet-stream";
                if (path.endsWith(".html")) ct = "text/html; charset=utf-8";
                else if (path.endsWith(".js")) ct = "application/javascript; charset=utf-8";
                else if (path.endsWith(".css")) ct = "text/css; charset=utf-8";
                byte[] b = java.nio.file.Files.readAllBytes(file);
                ex.getResponseHeaders().set("Content-Type", ct);
                ex.sendResponseHeaders(200, b.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(b); }
            } catch (Exception e) { try { sendError(ex, 500, e.getMessage()); } catch (IOException ignored) {} }
        });
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();

        // write PID file so helper scripts can stop the server
        try {
            long pid = ProcessHandle.current().pid();
            java.nio.file.Files.writeString(Path.of("server.pid"), String.valueOf(pid));
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try { java.nio.file.Files.deleteIfExists(Path.of("server.pid")); } catch (Exception ignored) {}
            }));
            System.out.println("SimpleServer PID=" + pid);
        } catch (Throwable t) {
            // ignore PID write failures
        }

        System.out.println("SimpleServer listening on port " + port + " (http://localhost:" + port + "/)");
    }

    // --- Admin handlers ---
    static abstract class BaseAdminHandler implements HttpHandler {
        protected final AdminManager adminManager; protected final Map<String,String> sessions;
        BaseAdminHandler(AdminManager m, Map<String,String> s) { this.adminManager = m; this.sessions = s; }
        protected boolean isAdmin(HttpExchange ex) {
            List<String> auth = ex.getRequestHeaders().getOrDefault("Authorization", List.of());
            if (auth.isEmpty()) return false; String t = auth.get(0).trim(); if (t.startsWith("Bearer ")) t = t.substring(7);
            String u = sessions.get(t); return "admin".equals(u);
        }
        protected void requireAdmin(HttpExchange ex) throws IOException { if (!isAdmin(ex)) sendError(ex, 401, "admin required"); }
    }

    static class AdminCreateHandler extends BaseAdminHandler {
        AdminCreateHandler(AdminManager m, Map<String,String> s){ super(m,s); }
        public void handle(HttpExchange ex) throws IOException { try { if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; } requireAdmin(ex); String body = readBody(ex); Map<String,Object> m = parseJson(body); String title = optString(m,"title"); if (title==null) { sendError(ex,400,"title required"); return; } com.quizapp.model.Quiz q = adminManager.createQuiz(title, null); sendJson(ex,201,"{\"id\":\""+escape(q.getId())+"\",\"title\":\""+escape(q.getTitle())+"\"}"); } catch (Exception e){ sendError(ex,500,e.getMessage()); } }
    }

    static class AdminUpdateTitleHandler extends BaseAdminHandler {
        AdminUpdateTitleHandler(AdminManager m, Map<String,String> s){ super(m,s); }
        public void handle(HttpExchange ex) throws IOException { try { if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; } requireAdmin(ex); Map<String,Object> m = parseJson(readBody(ex)); String id = optString(m,"id"); String title = optString(m,"title"); if (id==null||title==null){ sendError(ex,400,"id and title required"); return; } adminManager.updateQuizTitle(id,title); sendJson(ex,200,"{\"status\":\"ok\"}"); } catch(Exception e){ sendError(ex,500,e.getMessage()); } }
    }

    static class AdminDeleteHandler extends BaseAdminHandler {
        AdminDeleteHandler(AdminManager m, Map<String,String> s){ super(m,s); }
        public void handle(HttpExchange ex) throws IOException { try { if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; } requireAdmin(ex); Map<String,Object> m = parseJson(readBody(ex)); String id = optString(m,"id"); if (id==null){ sendError(ex,400,"id required"); return; } adminManager.deleteQuiz(id); sendJson(ex,200,"{\"status\":\"ok\"}"); } catch(Exception e){ sendError(ex,500,e.getMessage()); } }
    }

    static class AdminAddQuestionHandler extends BaseAdminHandler {
        AdminAddQuestionHandler(AdminManager m, Map<String,String> s){ super(m,s); }
        public void handle(HttpExchange ex) throws IOException { try { if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; } requireAdmin(ex); Map<String,Object> m = parseJson(readBody(ex)); String id = optString(m,"id"); String title = optString(m,"title"); Object opts = m.get("options"); Object corr = m.get("correct"); if (id==null||title==null||!(opts instanceof List)) { sendError(ex,400,"id,title,options required"); return; } java.util.List<String> options = new ArrayList<>(); for (Object o : (List<Object>) opts) options.add(o.toString()); Set<Integer> correct = new HashSet<>(); if (corr instanceof List) for (Object o : (List<Object>) corr) try { correct.add(((Number)o).intValue()); } catch(Exception ignored){} com.quizapp.model.Question q = new com.quizapp.model.Question(title, options, correct); adminManager.addQuestion(id, q); sendJson(ex,200,"{\"status\":\"ok\"}"); } catch(Exception e){ sendError(ex,500,e.getMessage()); } }
    }

    static class AdminRemoveQuestionHandler extends BaseAdminHandler {
        AdminRemoveQuestionHandler(AdminManager m, Map<String,String> s){ super(m,s); }
        public void handle(HttpExchange ex) throws IOException { try { if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; } requireAdmin(ex); Map<String,Object> m = parseJson(readBody(ex)); String id = optString(m,"id"); Object idx = m.get("index"); if (id==null||idx==null) { sendError(ex,400,"id and index required"); return; } int index = ((Number)idx).intValue(); adminManager.removeQuestion(id, index); sendJson(ex,200,"{\"status\":\"ok\"}"); } catch(Exception e){ sendError(ex,500,e.getMessage()); } }
    }

    // --- Auth handlers (login / signup) ---
    static class AuthHandler implements HttpHandler {
        private final UserStore fileUserStore;
        private final DbUserStore dbUserStore;
        private final Map<String,String> sessions;
        AuthHandler(UserStore fs, DbUserStore db, Map<String,String> sessions) { this.fileUserStore = fs; this.dbUserStore = db; this.sessions = sessions; }
        public void handle(HttpExchange ex) throws IOException {
            try {
                if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; }
                String body = readBody(ex); Map<String,Object> m = parseJson(body);
                String username = optString(m, "username"); String password = optString(m, "password");
                if (username == null || password == null) { sendError(ex, 400, "username and password required"); return; }
                Optional<com.quizapp.model.User> found = (dbUserStore != null) ? dbUserStore.findByUsername(username) : fileUserStore.findByUsername(username);
                if (found.isEmpty()) { sendError(ex, 401, "invalid credentials"); return; }
                UserStore us = fileUserStore; // use file hasher
                String hashed = us.hashPassword(found.get().getSalt(), password);
                if (!hashed.equals(found.get().getPasswordHash())) { sendError(ex, 401, "invalid credentials"); return; }
                // issue simple token (not secure): base64(username + timestamp)
                String token = Base64.getUrlEncoder().withoutPadding().encodeToString((username+":"+System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8));
                sessions.put(token, username);
                sendJson(ex, 200, "{\"token\":\""+token+"\",\"username\":\""+escape(username)+"\"}");
            } catch (Exception e) { sendError(ex, 500, e.getMessage()); }
        }
    }

    static class SignupHandler implements HttpHandler {
        private final UserStore fileUserStore;
        private final DbUserStore dbUserStore;
        private final Map<String,String> sessions;
        SignupHandler(UserStore fs, DbUserStore db, Map<String,String> sessions) { this.fileUserStore = fs; this.dbUserStore = db; this.sessions = sessions; }
        public void handle(HttpExchange ex) throws IOException {
            try {
                if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; }
                String body = readBody(ex); Map<String,Object> m = parseJson(body);
                String username = optString(m, "username"); String password = optString(m, "password");
                if (username == null || password == null) { sendError(ex, 400, "username and password required"); return; }
                // check exists
                Optional<com.quizapp.model.User> found = (dbUserStore != null) ? dbUserStore.findByUsername(username) : fileUserStore.findByUsername(username);
                if (found.isPresent()) { sendError(ex, 409, "username exists"); return; }
                String salt = fileUserStore.generateSalt(); String h = fileUserStore.hashPassword(salt, password);
                com.quizapp.model.User u = new com.quizapp.model.User(username, salt, h);
                boolean ok = (dbUserStore != null) ? dbUserStore.save(u) : fileUserStore.save(u);
                if (!ok) { sendError(ex, 500, "failed to save user"); return; }
                String token = Base64.getUrlEncoder().withoutPadding().encodeToString((username+":"+System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8));
                sessions.put(token, username);
                sendJson(ex, 201, "{\"token\":\""+token+"\",\"username\":\""+escape(username)+"\"}");
            } catch (Exception e) { sendError(ex, 500, e.getMessage()); }
        }
    }

    // Handler for GET /api/quizzes
    static class QuizzesHandler implements HttpHandler {
        private final QuizStore quizStore;
        QuizzesHandler(QuizStore quizStore) { this.quizStore = quizStore; }
        public void handle(HttpExchange ex) throws IOException {
            try {
                if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; }
                Collection<Quiz> list = quizStore.list();
                StringBuilder sb = new StringBuilder();
                sb.append("[");
                boolean first = true;
                for (Quiz q : list) {
                    if (!first) sb.append(",");
                    first = false;
                    sb.append("{");
                    sb.append(jsonKV("id", q.getId())).append(",");
                    sb.append(jsonKV("title", q.getTitle())).append(",");
                    sb.append("\"questionCount\":").append(q.size());
                    sb.append("}");
                }
                sb.append("]");
                sendJson(ex, 200, sb.toString());
            } catch (Exception e) {
                sendError(ex, 500, e.getMessage());
            }
        }
    }

    // Handler for POST /api/feedback
    static class FeedbackHandler implements HttpHandler {
        private final com.quizapp.core.FeedbackStore fileFeedbackStore;
        FeedbackHandler(com.quizapp.core.FeedbackStore fs) { this.fileFeedbackStore = fs; }
        public void handle(HttpExchange ex) throws IOException {
            try {
                if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; }
                String body = readBody(ex);
                Map<String, Object> map = parseJson(body);
                String attemptId = optString(map, "attemptId");
                String quizId = optString(map, "quizId");
                String quizTitle = optString(map, "quizTitle");
                String username = optString(map, "username");
                String message = optString(map, "message");
                if (message == null || message.isBlank()) { sendError(ex, 400, "message is required"); return; }
                com.quizapp.model.Feedback f = new com.quizapp.model.Feedback(attemptId == null ? UUID.randomUUID().toString() : attemptId, quizId, quizTitle, username == null ? "anonymous" : username, message);
                fileFeedbackStore.save(f);
                sendJson(ex, 201, "{\"status\":\"ok\"}");
            } catch (Exception e) {
                sendError(ex, 500, e.getMessage());
            }
        }
    }

    // Handler for /api/quizzes/{id} GET and POST attempts
    static class QuizDetailAndAttemptHandler implements HttpHandler {
        private final QuizStore quizStore;
        private final DbAttemptStore dbAttemptStore;
        private final AttemptStore fileAttemptStore;
        QuizDetailAndAttemptHandler(QuizStore qs, DbAttemptStore d, AttemptStore f) { this.quizStore = qs; this.dbAttemptStore = d; this.fileAttemptStore = f; }
        public void handle(HttpExchange ex) throws IOException {
            try {
                URI uri = ex.getRequestURI();
                String path = uri.getPath(); // /api/quizzes/{id} or /api/quizzes/{id}/attempts
                String base = "/api/quizzes/";
                if (!path.startsWith(base)) { sendError(ex, 404, "Not found"); return; }
                String tail = path.substring(base.length());
                if (tail.isEmpty()) { sendError(ex, 404, "Not found"); return; }
                String[] parts = tail.split("/", 3);
                String id = parts[0];
                Quiz q = null;
                for (Quiz z : quizStore.list()) if (z.getId().equals(id)) { q = z; break; }
                if (q == null) { sendError(ex, 404, "Quiz not found"); return; }

                if (parts.length == 1 && "GET".equalsIgnoreCase(ex.getRequestMethod())) {
                    // return quiz detail as well-formed JSON: { id, title, questions: [ { title, options: [...] } ] }
                    StringBuilder sb = new StringBuilder();
                    sb.append("{");
                    sb.append(jsonKV("id", q.getId())).append(",");
                    sb.append(jsonKV("title", q.getTitle())).append(",");
                    sb.append("\"questions\":[");
                    for (int i = 0; i < q.size(); i++) {
                        Question qu = q.getQuestions().get(i);
                        sb.append("{");
                        sb.append(jsonKV("title", qu.getTitle())).append(",");
                        sb.append("\"options\":[");
                        for (int j = 0; j < qu.getOptions().size(); j++) {
                            sb.append(jsonString(qu.getOptions().get(j)));
                            if (j < qu.getOptions().size() - 1) sb.append(",");
                        }
                        sb.append("]");
                        sb.append("}");
                        if (i < q.size() - 1) sb.append(",");
                    }
                    sb.append("]}");
                    sendJson(ex, 200, sb.toString());
                    return;
                }

                // POST attempts: /api/quizzes/{id}/attempts
                if (parts.length >= 2 && "attempts".equalsIgnoreCase(parts[1]) && "POST".equalsIgnoreCase(ex.getRequestMethod())) {
                    String body = readBody(ex);
                    Map<String, Object> map = parseJson(body);
                    String username = optString(map, "username");
                    Object answersObj = map.get("answers");
                    List<Set<Integer>> answers = new ArrayList<>();
                    if (answersObj instanceof List) {
                        //noinspection unchecked
                        List<Object> outer = (List<Object>) answersObj;
                        for (Object o : outer) {
                            Set<Integer> s = new HashSet<>();
                            if (o instanceof List) {
                                //noinspection unchecked
                                for (Object in : (List<Object>) o) {
                                    try { s.add(((Number) in).intValue()); } catch (Exception ignored) {}
                                }
                            }
                            answers.add(s);
                        }
                    } else {
                        // fallback: treat as empty answers
                        for (int i = 0; i < q.size(); i++) answers.add(new HashSet<>());
                    }

                    // Evaluate
                    Quiz temp = new Quiz(q.getId() + "-session", q.getTitle());
                    for (Question t : q.getQuestions()) temp.addQuestion(t);
                    QuizManager mgr = new QuizManager(temp);
                    QuizManager.Result result = mgr.evaluate(answers);

                    Attempt a = new Attempt(q.getId(), q.getTitle(), username == null || username.isBlank() ? "anonymous" : username, result.getCorrectCount(), result.getTotal());
                    // persist
                    if (dbAttemptStore != null) dbAttemptStore.save(a); else fileAttemptStore.save(a);

                    String resp = "{" + jsonKV("correct", String.valueOf(result.getCorrectCount())) + "," + jsonKV("total", String.valueOf(result.getTotal())) + "," + jsonKV("percent", String.format("%.2f", result.getPercent())) + "}";
                    sendJson(ex, 201, resp);
                    return;
                }

                sendError(ex, 405, "Method not allowed");
            } catch (Exception e) {
                sendError(ex, 500, e.getMessage());
            }
        }
    }

    // GET /api/attempts - returns attempts visible to caller
    static class AttemptsHandler implements HttpHandler {
        private final DbAttemptStore dbAttemptStore;
        private final AttemptStore fileAttemptStore;
        private final Map<String,String> sessions;
        AttemptsHandler(DbAttemptStore d, AttemptStore f, Map<String,String> sessions) { this.dbAttemptStore = d; this.fileAttemptStore = f; this.sessions = sessions; }
        public void handle(HttpExchange ex) throws IOException {
            try {
                if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; }
                // Determine requester: admin may see all, others only their attempts
                List<String> auth = ex.getRequestHeaders().getOrDefault("Authorization", List.of());
                String token = null; if (!auth.isEmpty()) { token = auth.get(0).trim(); if (token.startsWith("Bearer ")) token = token.substring(7); }
                String username = null; if (token != null) username = sessions.get(token);
                boolean isAdmin = "admin".equals(username);
                java.util.List<com.quizapp.model.Attempt> attempts = (dbAttemptStore != null) ? dbAttemptStore.listAll() : fileAttemptStore.listAll();
                String q = ex.getRequestURI().getQuery(); String filterQuiz = null; if (q != null) {
                    for (String part : q.split("&")) {
                        if (part.startsWith("quizId=")) filterQuiz = java.net.URLDecoder.decode(part.substring(7), StandardCharsets.UTF_8);
                    }
                }
                StringBuilder sb = new StringBuilder(); sb.append("["); boolean first=true;
                for (com.quizapp.model.Attempt a : attempts) {
                    if (!isAdmin) {
                        if (username == null) continue; // not logged in -> no attempts
                        if (!username.equals(a.getUsername())) continue;
                    }
                    if (filterQuiz != null && !filterQuiz.isBlank() && !filterQuiz.equals(a.getQuizId())) continue;
                    if (!first) sb.append(','); first = false;
                    sb.append('{'); sb.append(jsonKV("id", a.getId())).append(','); sb.append(jsonKV("quizId", a.getQuizId())).append(','); sb.append(jsonKV("quizTitle", a.getQuizTitle())).append(','); sb.append(jsonKV("username", a.getUsername())).append(','); sb.append(jsonKV("timestamp", a.getTimestamp().toString())).append(','); sb.append("\"correct\":").append(a.getCorrect()).append(','); sb.append("\"total\":").append(a.getTotal()).append(','); sb.append(jsonKV("percent", String.format("%.2f", a.getPercent())));
                    sb.append('}');
                }
                sb.append(']');
                sendJson(ex, 200, sb.toString());
            } catch (Exception e) { sendError(ex, 500, e.getMessage()); }
        }
    }

    // GET /api/leaderboard?quizId=...&type=best|avg|total&limit=10
    static class LeaderboardHandler implements HttpHandler {
        private final DbAttemptStore dbAttemptStore;
        private final AttemptStore fileAttemptStore;
        LeaderboardHandler(DbAttemptStore d, AttemptStore f) { this.dbAttemptStore = d; this.fileAttemptStore = f; }
        public void handle(HttpExchange ex) throws IOException {
            try {
                if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) { sendMethodNotAllowed(ex); return; }
                String query = ex.getRequestURI().getQuery(); Map<String,String> params = new HashMap<>();
                if (query != null) for (String part : query.split("&")) {
                    int i = part.indexOf('='); if (i>0) params.put(java.net.URLDecoder.decode(part.substring(0,i), StandardCharsets.UTF_8), java.net.URLDecoder.decode(part.substring(i+1), StandardCharsets.UTF_8));
                }
                String quizId = params.get("quizId"); if (quizId == null) { sendError(ex,400,"quizId required"); return; }
                String type = params.getOrDefault("type","best"); int limit = 10; try { if (params.containsKey("limit")) limit = Integer.parseInt(params.get("limit")); } catch(Exception ignored){}
                java.util.List<com.quizapp.model.Attempt> attempts = (dbAttemptStore != null) ? dbAttemptStore.listAll() : fileAttemptStore.listAll();
                com.quizapp.core.Leaderboard lb = new com.quizapp.core.Leaderboard(attempts);
                StringBuilder sb = new StringBuilder(); sb.append('[');
                List<com.quizapp.core.Leaderboard.Entry> entries;
                if ("avg".equalsIgnoreCase(type)) entries = lb.topByAverage(quizId, limit); else if ("total".equalsIgnoreCase(type)) entries = lb.topByTotalScore(quizId, limit); else entries = lb.topByBestScore(quizId, limit);
                boolean first=true;
                for (com.quizapp.core.Leaderboard.Entry e : entries) {
                    if (!first) sb.append(','); first=false;
                    sb.append('{'); sb.append(jsonKV("username", e.getUsername())).append(','); sb.append(jsonKV("score", String.valueOf(e.getScore()))).append(','); sb.append(jsonKV("avg", String.format("%.2f", e.getAvg()))); sb.append('}');
                }
                sb.append(']');
                sendJson(ex, 200, sb.toString());
            } catch (Exception e) { sendError(ex,500,e.getMessage()); }
        }
    }

    // --- small helpers ---
    private static void sendJson(HttpExchange ex, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static void sendError(HttpExchange ex, int code, String msg) throws IOException {
        String json = "{\"error\":\"" + escape(msg) + "\"}";
        sendJson(ex, code, json);
    }

    private static void sendMethodNotAllowed(HttpExchange ex) throws IOException { sendError(ex, 405, "Method not allowed"); }

    private static String readBody(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096]; int r; while ((r = in.read(buf)) != -1) baos.write(buf, 0, r);
            return baos.toString(StandardCharsets.UTF_8);
        }
    }

    // Very small JSON parser for the limited shapes we expect. Returns nested Lists/Maps/Numbers/Strings or null.
    // NOTE: this is intentionally minimal and doesn't handle all JSON edge cases.
    private static Map<String, Object> parseJson(String s) {
        if (s == null) return Collections.emptyMap();
        s = s.trim();
        if (s.isEmpty()) return Collections.emptyMap();
        try {
            // We'll attempt a very small recursive descent for object starting with '{'
            JsonReader jr = new JsonReader(s);
            Object o = jr.readValue();
            if (o instanceof Map) return (Map<String, Object>) o; else return Collections.emptyMap();
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private static String optString(Map<String, Object> m, String k) {
        if (m == null) return null; Object v = m.get(k); return v == null ? null : v.toString();
    }

    private static String jsonKV(String key, String value) {
        boolean isNum = value != null && value.matches("^-?\\d+(\\.\\d+)?$");
        String val = isNum ? value : jsonString(value);
        return "\"" + escape(key) + "\":" + val;
    }

    private static String jsonString(String s) { return s == null ? "null" : "\"" + escape(s) + "\""; }

    private static String escape(String s) { if (s == null) return ""; return s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r"); }

    // --- Minimal JSON reader supporting objects, arrays, strings, numbers, booleans, null ---
    static class JsonReader {
        private final String s; private int p = 0;
        JsonReader(String s) { this.s = s; }
        void skipWs() { while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++; }
        char cur() { return s.charAt(p); }
        Object readValue() {
            skipWs(); if (p >= s.length()) return null;
            char c = cur();
            if (c == '{') return readObject();
            if (c == '[') return readArray();
            if (c == '"') return readString();
            if (c == 't' || c == 'f') return readBoolean();
            if (c == 'n') { readLiteral("null"); return null; }
            return readNumber();
        }
        Map<String,Object> readObject() {
            Map<String,Object> m = new LinkedHashMap<>(); p++; skipWs(); if (p < s.length() && cur() == '}') { p++; return m; }
            while (p < s.length()) {
                String k = (String) readValue(); skipWs(); if (cur() == ':') p++; skipWs(); Object v = readValue(); m.put(k, v); skipWs(); if (cur() == ',') { p++; skipWs(); continue; } if (cur() == '}') { p++; break; }
            }
            return m;
        }
        List<Object> readArray() {
            List<Object> a = new ArrayList<>(); p++; skipWs(); if (p < s.length() && cur() == ']') { p++; return a; }
            while (p < s.length()) { Object v = readValue(); a.add(v); skipWs(); if (cur() == ',') { p++; skipWs(); continue; } if (cur() == ']') { p++; break; } }
            return a;
        }
        String readString() {
            StringBuilder sb = new StringBuilder(); p++; while (p < s.length()) { char c = s.charAt(p++); if (c == '"') break; if (c == '\\') { if (p >= s.length()) break; char n = s.charAt(p++); if (n == 'n') sb.append('\n'); else if (n == 'r') sb.append('\r'); else if (n == 't') sb.append('\t'); else sb.append(n); } else sb.append(c); } return sb.toString();
        }
        Boolean readBoolean() { if (s.startsWith("true", p)) { p += 4; return Boolean.TRUE; } p += 5; return Boolean.FALSE; }
        void readLiteral(String lit) { if (s.startsWith(lit, p)) p += lit.length(); }
        Number readNumber() {
            int start = p; while (p < s.length() && ("0123456789+-.eE".indexOf(s.charAt(p)) >= 0)) p++; String tok = s.substring(start, p); try { if (tok.indexOf('.') >= 0 || tok.indexOf('e') >= 0 || tok.indexOf('E') >= 0) return Double.parseDouble(tok); return Long.parseLong(tok); } catch (Exception e) { return 0; }
        }
    }
}
