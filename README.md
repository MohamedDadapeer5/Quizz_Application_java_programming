# Online Quiz Application (MVP)

Author: Mohamed Daadapeer

This repository contains a small educational Online Quiz Application written in Java.
It includes:
- A Swing GUI (`GuiApp`) for users to take quizzes.
- Console apps (`App`, `AdminApp`).
- CSV-backed persistence with optional SQLite via JDBC (put the JDBC jar in `lib/`).
- A lightweight built-in HTTP server (`com.quizapp.backend.simple.SimpleServer`) for quick REST access (no Maven required).

Quick start — what to install
1. Install a JDK (17+). JDK 21 or 25 recommended. Make sure `java` is on your PATH.
2. (Optional) Install Maven if you plan to build/run the Spring Boot backend under `backend/`.
3. (Optional) If you want SQLite persistence, download a compatible SQLite JDBC jar (example: `sqlite-jdbc-3.42.0.0.jar`) and place it in the repository's `lib\` folder.

Build (PowerShell)
1. Open PowerShell and go to the project root:
```powershell
cd "C:\Users\moham\OneDrive\Videos\java_internship"
```
2. Compile using the helper script (it handles javac source-list encoding issues):
```powershell
.\build.ps1 -Action build
```

Run the GUI (Swing)
- With SQLite driver on the classpath and to suppress native-access warnings on some JDKs:
```powershell
java --enable-native-access=ALL-UNNAMED -cp "target\classes;lib\sqlite-jdbc-3.42.0.0.jar" com.quizapp.GuiApp
```
- Without SQLite (default CSV fallback):
```powershell
java -cp "target\classes" com.quizapp.GuiApp
```

Run console apps
- User (quiz runner):
```powershell
java -cp "target\classes" com.quizapp.App
```
- Admin console:
```powershell
java -cp "target\classes" com.quizapp.AdminApp
```

Run the lightweight HTTP server (no Maven required)
```powershell
java -cp "target\classes;lib\sqlite-jdbc-3.42.0.0.jar" com.quizapp.backend.simple.SimpleServer
# Server listens on http://localhost:8081
```

Basic API examples (PowerShell)
- List quizzes:
```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8081/api/quizzes"
```
- Get quiz details:
```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8081/api/quizzes/<quizId>"
```
- Submit an attempt (replace <quizId>):
```powershell
$body = @{ username = "bob"; answers = @( @(2), @(1) ) } | ConvertTo-Json -Depth 5
Invoke-RestMethod -Method Post -Uri "http://localhost:8081/api/quizzes/<quizId>/attempts" -Body $body -ContentType 'application/json'
```
- Submit feedback:
```powershell
$fb = @{ attemptId = "<attemptId>"; quizId = "<quizId>"; quizTitle = "Title"; username = "bob"; message = "Great quiz" } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://localhost:8081/api/feedback" -Body $fb -ContentType 'application/json'
```

Troubleshooting
- "mvn: The term 'mvn' is not recognized": Install Maven or use the lightweight server (no Maven required).
- If you see native-access warnings with SQLite on modern JDKs, run the GUI with `--enable-native-access=ALL-UNNAMED` as shown above.
- If compilation fails due to javac @sources.txt issues in PowerShell, use `build.ps1 -Action build` which writes `sources.txt` safely.

Developer notes
- Source: `src/main/java/com/quizapp/` (GUI, console, core, models).
- Data files: `data/users.csv`, `data/attempts.csv`, `data/feedback.csv`, optional `data/quiz.db`.
- Put JDBC jar (if used) in `lib\`.
- Tests (if present) can be run with Maven: `mvn test`.

Security & limitations
- Educational MVP only. Do not expose to untrusted networks without hardening.
- Authentication: local username/password with salted PBKDF2 hashing. Consider HTTPS and better auth for production.

License
- Provided as-is for educational use. No warranty.

Need help?
- I can:
	- Replace the lightweight JSON parsing with Jackson/Gson and add validation.
	- Add a Dockerfile and `docker-compose.yml` to run server + SQLite.
	- Bundle icons for the GUI eye toggle and improve UI polish.
Tell me which and I'll implement it next.

And also Pushed in Docker Container