# Stage 1: Build React + Monaco Frontend
FROM node:20-alpine AS frontend-build
WORKDIR /app/frontend
COPY Frontend/package.json Frontend/package-lock.json* ./
RUN npm install --no-audit --no-fund
COPY Frontend/ ./
RUN npm run build

# Stage 2: Build Spring Boot Backend with Embedded Frontend Static Assets
FROM maven:3.9.9-eclipse-temurin-21-alpine AS backend-build
WORKDIR /app/backend
COPY Backend/pom.xml ./
RUN mvn -B dependency:go-offline
COPY Backend/src ./src
COPY --from=frontend-build /app/frontend/dist ./src/main/resources/static
RUN mvn -B -DskipTests package

# Stage 3: Minimal Production Runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=backend-build /app/backend/target/shadowbase-backend-1.0.0.jar /app/shadowbase.jar
ENV SERVER_PORT=8080
ENV SHADOWBASE_MOCK_CDC_ENABLED=true
ENV SHADOWBASE_TESTCONTAINERS_ENABLED=false
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java -Dserver.port=${PORT:-8080} -jar /app/shadowbase.jar"]
