# 前端运行镜像：使用已构建的 dist，由 Nginx 托管静态资源并反向代理 /api
# 构建上下文为仓库根目录（见 docker-compose.yml），构建前先执行：
#   cd frontend && pnpm build
FROM nginx:1.27-alpine

LABEL org.opencontainers.image.title="lowcode-viz-frontend" \
      org.opencontainers.image.description="Nginx-hosted Vue 3 frontend of the low-code data visualization platform"

ENV TZ=Asia/Shanghai

COPY frontend/dist /usr/share/nginx/html
COPY deploy/nginx.conf /etc/nginx/nginx.conf

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD ["wget", "-qO-", "http://127.0.0.1/healthz"]
