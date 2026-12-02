# Build jar
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
# gradlew có thể mang ký tự xuống dòng kiểu Windows và chưa có quyền thực thi
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
COPY src ./src
RUN ./gradlew bootJar --no-daemon

# Chạy ứng dụng bằng người dùng thường
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN useradd --system --create-home novamart && mkdir -p /app/uploads && chown novamart /app/uploads
COPY --from=build /src/build/libs/NovaMart-*.jar app.jar
USER novamart
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
