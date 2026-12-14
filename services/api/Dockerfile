FROM node:26.14.0-trixie-slim@sha256:0266f6c9d930c7e62881a56f737231ea23fc02b0e96703da0784a09032f71389 AS build

WORKDIR /workspace
COPY scripts/install-corepack.sh /tmp/install-corepack.sh
RUN sh /tmp/install-corepack.sh && rm /tmp/install-corepack.sh

COPY package.json pnpm-workspace.yaml pnpm-lock.yaml .npmrc ./
COPY services/api/package.json services/api/package.json
RUN pnpm install --frozen-lockfile

COPY . .
RUN pnpm --filter @tandem-for-actual/api build \
    && pnpm --filter @tandem-for-actual/api deploy --prod /production/api \
    && rm -f /production/api/node_modules/.modules.yaml /production/api/node_modules/.pnpm-workspace-state-v1.json

FROM node:26.14.0-trixie-slim@sha256:0266f6c9d930c7e62881a56f737231ea23fc02b0e96703da0784a09032f71389 AS runtime

ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=19753

WORKDIR /app
COPY --from=build --chown=node:node /production/api ./

ARG TANDEM_VERSION=""
ARG TANDEM_COMMIT=""
ARG TANDEM_BUILD_DATE=""
ENV TANDEM_VERSION=$TANDEM_VERSION \
    TANDEM_COMMIT=$TANDEM_COMMIT \
    TANDEM_BUILD_DATE=$TANDEM_BUILD_DATE
LABEL org.opencontainers.image.source=https://github.com/Nischay-Pro/tandem \
      org.opencontainers.image.version=$TANDEM_VERSION \
      org.opencontainers.image.revision=$TANDEM_COMMIT \
      org.opencontainers.image.created=$TANDEM_BUILD_DATE

USER node
EXPOSE 19753
HEALTHCHECK --interval=15s --timeout=3s --start-period=30s --retries=3 \
    CMD node -e "fetch('http://127.0.0.1:19753/extension/v1/health/ready').then((r) => process.exit(r.ok ? 0 : 1)).catch(() => process.exit(1))"
CMD ["node", "dist/entrypoint.js"]
