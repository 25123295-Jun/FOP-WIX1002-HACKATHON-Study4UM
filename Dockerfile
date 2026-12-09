FROM eclipse-temurin:17-jdk-alpine
WORKDIR /app
COPY . .
RUN mkdir -p out && javac -encoding UTF-8 -d out umstudyspot/*.java
EXPOSE 8080
CMD ["java", "-cp", "out", "umstudyspot.MainApp"]
