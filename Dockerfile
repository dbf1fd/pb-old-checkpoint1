FROM node:22-alpine
WORKDIR /app
COPY scripts/guard-watch.mjs /app/guard-watch.mjs
COPY scripts/pb/guard-resolve.mjs /app/pb/guard-resolve.mjs
ENV NODE_ENV=production
USER node
CMD ["node", "/app/guard-watch.mjs", "--loop"]
