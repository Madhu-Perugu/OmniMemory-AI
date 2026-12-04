FROM maven:3.9.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests -B

FROM eclipse-temurin:25-jre-noble
WORKDIR /app
RUN useradd --system --uid 1001 omnimemory && mkdir -p /data && chown omnimemory:omnimemory /data
COPY --from=build /app/target/omnimemory-ai-*.jar app.jar
USER omnimemory
VOLUME ["/data"]
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=prod
ENV OMNIMEMORY_DB_PATH=/data/omnimemory.db
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
