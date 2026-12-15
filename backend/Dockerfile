FROM rustlang/rust:nightly-bookworm AS build
WORKDIR /src
COPY Cargo.toml Cargo.lock rust-toolchain.toml ./
COPY src ./src
COPY migrations ./migrations
COPY migrations_sqlite ./migrations_sqlite
RUN cargo build --release

FROM debian:bookworm-slim
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /src/target/release/slavsztanga /usr/local/bin/slavsztanga
USER 65534:65534
EXPOSE 8080
CMD ["slavsztanga"]
