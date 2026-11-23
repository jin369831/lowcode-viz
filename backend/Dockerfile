# 后端运行镜像：使用已打包的 jar，避免在镜像内重复下载 Maven 依赖
# 构建上下文为仓库根目录（见 docker-compose.yml），构建前先执行：
#   cd backend && mvn -B -DskipTests package
FROM eclipse-temurin:21-jre

LABEL org.opencontainers.image.title="lowcode-viz-backend" \
      org.opencontainers.image.description="Spring Boot backend of the low-code data visualization platform"

WORKDIR /app

COPY backend/target/lowcode-viz-backend-0.0.1-SNAPSHOT.jar /app/app.jar

ENV TZ=Asia/Shanghai \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-Xms256m -Xmx512m -Dfile.encoding=UTF-8"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /api/health HTTP/1.0\\r\\n\\r\\n' >&3 && head -1 <&3 | grep -q '200'"]

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
