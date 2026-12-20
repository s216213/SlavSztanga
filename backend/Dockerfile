# syntax=docker/dockerfile:1
FROM rustlang/rust:nightly-bookworm AS build
WORKDIR /src
COPY VERSION.toml /VERSION.toml
COPY backend/Cargo.toml backend/Cargo.lock backend/rust-toolchain.toml backend/build.rs ./
COPY backend/src ./src
COPY backend/migrations ./migrations
COPY backend/migrations_sqlite ./migrations_sqlite
# Cache BuildKit na VM: rejestr crate'ów i target zostają między
# deployami, więc przy zmianie tylko kodu aplikacji zależności nie
# kompilują się od zera. Binarny plik kopiujemy poza cache mount,
# bo zawartość mounta nie trafia do warstwy obrazu.
RUN --mount=type=cache,target=/usr/local/cargo/registry \
    --mount=type=cache,target=/usr/local/cargo/git \
    --mount=type=cache,target=/src/target \
    cargo build --release \
    && cp /src/target/release/slavsztanga /usr/local/bin/slavsztanga

FROM debian:bookworm-slim
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /usr/local/bin/slavsztanga /usr/local/bin/slavsztanga
USER 65534:65534
EXPOSE 8080
CMD ["slavsztanga"]
