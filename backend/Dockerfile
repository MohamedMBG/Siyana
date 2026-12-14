FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /app
RUN apt-get update && apt-get install --yes --no-install-recommends curl unzip \
    && rm -rf /var/lib/apt/lists/*
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN chmod +x mvnw && ./mvnw --batch-mode --no-transfer-progress package -DskipTests

FROM eclipse-temurin:21-jre-noble
WORKDIR /app
RUN apt-get update && apt-get install --yes --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /app/target/siyana-backend-0.0.1-SNAPSHOT.jar /app/siyana.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/siyana.jar"]
