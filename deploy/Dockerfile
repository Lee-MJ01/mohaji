# 빌드 위치는 저장소 루트다 (compose.yaml 의 context: ..)
FROM node:24-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /src
COPY spring-project/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY spring-project/src ./src
RUN mvn -B -q package -DskipTests && cp target/spring-project-*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 mohaji \
 && mkdir -p /app /data/uploads /data/reports \
 && chown -R mohaji /data
WORKDIR /app
COPY --from=server /app.jar app.jar
COPY --from=web /web/dist web
USER mohaji
ENV FRONTEND_DIST=/app/web/ UPLOAD_DIR=/data/uploads REPORT_DIR=/data/reports SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
