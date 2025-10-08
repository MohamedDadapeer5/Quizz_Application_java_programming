# Multi-stage is unnecessary because we already compile locally with build.ps1
# This Dockerfile assumes you ran .\build.ps1 locally so target/classes exists.
# It copies compiled classes + lib jars and runs the SimpleServer.

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

# Copy compiled classes and libs
COPY target/classes/ ./classes/
COPY lib/ ./lib/
COPY data/ ./data/
COPY web/ ./www/

# Expose the port used by SimpleServer
EXPOSE 8081

# Default command runs SimpleServer on port 8081
CMD ["sh", "-c", "java -cp classes:lib/* com.quizapp.backend.simple.SimpleServer ${PORT:-8081}"]
