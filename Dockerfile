FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -U clean package -DskipTests

FROM eclipse-temurin:17-jre-jammy
RUN groupadd -r appgroup && useradd -r -g appgroup appuser
WORKDIR /app
RUN mkdir -p /app/data/images && chown -R appuser:appgroup /app
COPY --from=builder /build/target/animal-pic-service-1.0.0.jar /app/app.jar
USER appuser
EXPOSE 8080
ENV APP_STORAGE_DIR=/app/data/images
ENV SPRING_DATASOURCE_URL=jdbc:h2:file:/app/data/imagesdb;AUTO_SERVER=FALSE
ENV SPRING_DATASOURCE_DRIVER_CLASS_NAME=org.h2.Driver
ENV SPRING_DATASOURCE_USERNAME=sa
ENV SPRING_DATASOURCE_PASSWORD=
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]