# Online Quiz Application (MVP)

Author: Mohamed Dadapeer

LINK FOR PROJECT SCHREENSHOT
https://drive.google.com/drive/folders/15bj_5WHHC64dhKgGnqqxqpykBUtlTiwd?usp=sharing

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

Language: Java (JDK 21)

Simple description

This is a simple timer-based quiz application. Key features:

- Timer-based quizzes: each quiz enforces a time limit for answers.
- Users can take quizzes and select answers within the allotted time.
- Users can view their progress and see a leaderboard.
- Feedback is available: users can submit feedback on quizzes.
- Admin functionality:
	- Admins can log in and add, delete, or edit quizzes.
	- Admins can view leaderboard and feedback submissions.
	- Default admin credentials (GUI / admin console):
		- Username: admin
		- Password: adminpass

How the project is useful

- Educational: demonstrates a complete small application (GUI + console + lightweight HTTP server).
- Useful as a starter template for building more advanced quiz platforms (add authentication, persistence, analytics).

Project structure (important files)

- `src/main/java/com/quizapp/` — Java source code (GUI, console apps, core logic, models, server)
- `data/` — CSV data files used by the app (users, attempts, feedback)
- `lib/` — optional third-party jars (e.g. SQLite JDBC)
- `build.ps1` — PowerShell helper to compile and run
- `run-server.ps1` — helper to start the lightweight HTTP server
- `run-all.ps1` — convenience script to run common tasks
- `Dockerfile` — image that can run the server (expects compiled classes)

Commands (PowerShell)

Run these from the project root.

- Build (compile):

```powershell
.\build.ps1 -Action build
```

- Run GUI (after build):

```powershell
.\build.ps1 -Action runGui
```

- Run console app (user):

```powershell
.\build.ps1 -Action runApp
```

- Start server (background helper):

```powershell
.\run-server.ps1 -Port 8081
```

- Helper wrapper (examples):

```powershell
.\run-all.ps1 -Action build
.\run-all.ps1 -Action runGui
.\run-all.ps1 -Action server -Port 8081
```

Notes

- To enable SQLite persistence, drop a compatible SQLite JDBC jar (example: `sqlite-jdbc-3.42.0.0.jar`) into the `lib/` folder.
- This project is intended for learning and should not be exposed to untrusted networks without additional hardening.

License

Provided as-is for educational use.


## License

Provided as-is for educational use; no warranty.

---
