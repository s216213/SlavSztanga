FROM rustlang/rust:nightly-bookworm AS build
WORKDIR /src
COPY VERSION.toml /VERSION.toml
COPY backend/Cargo.toml backend/Cargo.lock backend/rust-toolchain.toml backend/build.rs ./
COPY backend/src ./src
COPY backend/migrations ./migrations
COPY backend/migrations_sqlite ./migrations_sqlite
RUN cargo build --release

FROM debian:bookworm-slim
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /src/target/release/slavsztanga /usr/local/bin/slavsztanga
USER 65534:65534
EXPOSE 8080
CMD ["slavsztanga"]
