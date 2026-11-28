# syntax=docker/dockerfile:1
FROM maven:3.9.9-eclipse-temurin-17 AS builder
ARG MODULE
WORKDIR /workspace

COPY pom.xml .
COPY cravedash-common/pom.xml cravedash-common/pom.xml
COPY eureka-server/pom.xml eureka-server/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml
COPY restaurant-service/pom.xml restaurant-service/pom.xml
COPY payment-service/pom.xml payment-service/pom.xml
COPY order-service/pom.xml order-service/pom.xml

COPY cravedash-common/src cravedash-common/src
COPY ${MODULE}/src ${MODULE}/src

RUN mvn -pl ${MODULE} -am package -DskipTests -B

FROM eclipse-temurin:17-jre-alpine
ARG MODULE
WORKDIR /app
RUN apk add --no-cache curl
COPY --from=builder /workspace/${MODULE}/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
