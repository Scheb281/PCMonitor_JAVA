FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies -DincludeScope=runtime
COPY src ./src
RUN mvn -B compile

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/classes ./classes
COPY --from=build /build/target/dependency ./lib
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-cp", "classes:lib/*", "com.example.server"]
