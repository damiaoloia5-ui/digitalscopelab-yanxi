# YanXi API 镜像（Staging/生产等价）
# 构建信息经 build-args 注入（staging-up.sh --build 自动带）：
#   docker build --build-arg BUILD_COMMIT=abc123 --build-arg BUILD_TIME=... --build-arg BUILD_ENV=staging ...
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY api.jar app.jar
ARG BUILD_VERSION=0.1.0
ARG BUILD_COMMIT=unknown
ARG BUILD_TIME=unknown
ARG BUILD_ENV=dev
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseG1GC" \
    YANXI_BUILD_VERSION=${BUILD_VERSION} \
    YANXI_BUILD_COMMIT=${BUILD_COMMIT} \
    YANXI_BUILD_TIME=${BUILD_TIME} \
    YANXI_BUILD_ENV=${BUILD_ENV}
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
