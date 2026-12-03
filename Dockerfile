# Imagem do backend. O front (Next.js) continua rodando fora do Docker; veja o README.
# As evidências NUNCA ficam dentro da imagem: /data/evidencias é um volume (docs/evidencias.md).

FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# O Maven Central às vezes responde 429 (muitas requisições); esperar e tentar de novo evita que o build inteiro falhe.
RUN for attempt in 1 2 3 4 5; do \
        ./mvnw -B -q dependency:go-offline && exit 0; \
        [ "$attempt" = 5 ] || sleep $((attempt * 15)); \
    done; \
    exit 1
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests && cp target/prumo-*.jar app.jar

FROM eclipse-temurin:25-jre
# Usuário sem privilégios, com UID fixo. A pasta de dados nasce com o dono certo, então um volume nomeado novo
# herda essa permissão e o app consegue gravar sem AccessDeniedException.
RUN groupadd --system --gid 10001 prumo \
    && useradd --system --uid 10001 --gid prumo --home-dir /app --shell /usr/sbin/nologin prumo \
    && mkdir -p /app /data/evidencias \
    && chown -R prumo:prumo /app /data/evidencias
WORKDIR /app
COPY --from=build --chown=prumo:prumo /workspace/app.jar app.jar
ENV SERVER_ADDRESS=0.0.0.0 \
    SERVER_PORT=8080 \
    PRUMO_STORAGE_DRIVER=local \
    PRUMO_STORAGE_ROOT=/data/evidencias
VOLUME ["/data/evidencias"]
USER prumo
EXPOSE 8080
ENTRYPOINT ["java", "--enable-native-access=ALL-UNNAMED", "-jar", "/app/app.jar"]
