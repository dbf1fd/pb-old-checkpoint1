FROM node:22-alpine
WORKDIR /app
COPY scripts/guard-watch.mjs /app/guard-watch.mjs
ENV NODE_ENV=production
USER node
CMD ["node", "/app/guard-watch.mjs", "--loop"]
