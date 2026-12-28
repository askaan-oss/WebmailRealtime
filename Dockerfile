# Stage 1: Build WAR with Maven + JDK 17
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /app

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

# Stage 2: Run on Apache Tomcat 9 + JDK 17
FROM tomcat:9.0-jdk17-temurin
RUN rm -rf /usr/local/tomcat/webapps/*

COPY --from=builder /app/target/*.war /usr/local/tomcat/webapps/ROOT.war

EXPOSE 8080

CMD ["sh", "-c", "sed -i \"s/port=\\\"8080\\\"/port=\\\"${PORT:-8080}\\\" maxSwallowSize=\\\"-1\\\" maxPostSize=\\\"65011712\\\"/g\" /usr/local/tomcat/conf/server.xml && catalina.sh run"]
