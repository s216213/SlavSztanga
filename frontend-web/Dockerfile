# syntax=docker/dockerfile:1
FROM node:26-alpine AS build
WORKDIR /app
RUN npm install -g pnpm@12.14.0
COPY frontend-web/package.json frontend-web/pnpm-lock.yaml ./
RUN --mount=type=cache,target=/root/.local/share/pnpm/store pnpm install --frozen-lockfile
COPY frontend-web/ ./
COPY VERSION.toml /VERSION.toml
ARG NEXT_PUBLIC_API_URL=
RUN --mount=type=cache,target=/app/.next/cache VERSION=$(node -e "const fs=require('fs');const t=fs.readFileSync('/VERSION.toml','utf8');const m=t.match(/version\\s*=\\s*\\\"([^\\\"]+)\\\"/);if(!m)process.exit(1);process.stdout.write(m[1])") \
  && export NEXT_PUBLIC_APP_VERSION="$VERSION" \
  && export NEXT_PUBLIC_API_URL="$NEXT_PUBLIC_API_URL" \
  && pnpm build

FROM node:26-alpine
WORKDIR /app
ENV NODE_ENV=production
ENV HOSTNAME=0.0.0.0
ENV PORT=3000
COPY --from=build /app/.next/standalone ./
COPY --from=build /app/.next/static ./.next/static
COPY --from=build /app/public ./public
EXPOSE 3000
CMD ["node", "server.js"]
