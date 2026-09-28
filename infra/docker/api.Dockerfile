# YanXi API 镜像（Staging/生产等价）
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY api.jar app.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseG1GC"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
