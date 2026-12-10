# Aux Fourneaux : serveur du site. Construit par GitHub Actions, publié sur ghcr.io/cedwik/auxfourneaux.
FROM rust:1.88-slim-bookworm AS build
WORKDIR /src
COPY serveur/Cargo.toml serveur/Cargo.lock ./
COPY serveur/src ./src
RUN cargo build --release --locked

# Image finale minimale : pas de shell, pas de gestionnaire de paquets.
FROM gcr.io/distroless/cc-debian12
ARG AF_BUILD=0
ARG AF_APPLI=""
ARG AF_DATE=""
ENV AF_BUILD=$AF_BUILD AF_APPLI=$AF_APPLI AF_DATE=$AF_DATE \
    FOURNEAUX_DATA=/data FOURNEAUX_WEB=/app/web FOURNEAUX_PORT=8450
COPY --from=build /src/target/release/auxfourneaux-serveur /app/auxfourneaux-serveur
COPY web /app/web
VOLUME /data
EXPOSE 8450
ENTRYPOINT ["/app/auxfourneaux-serveur"]
