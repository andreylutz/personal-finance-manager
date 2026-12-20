FROM maven:3.10.3-eclipse-temurin-17-noble AS build
WORKDIR /build
COPY pom.xml .
COPY src/main/ src/main/
RUN mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre-noble
ENV LANG=C.UTF-8
RUN install -d -o 10001 -g 10001 /app/work /app/work/data /app/work/exports
COPY --from=build /build/target/personal-finance-manager-java-*.jar /app/app.jar
WORKDIR /app/work
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
