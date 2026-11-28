# syntax=docker/dockerfile:1
#
# Imagem da API em duas etapas (multi-stage build):
#   1. "build":   tem JDK + Maven e compila o jar. É grande e é descartada.
#   2. "runtime": tem só o JRE e o jar. É a imagem que roda.
# Assim a imagem final não carrega compilador, código-fonte nem o cache do Maven.
#
# Nenhum segredo entra aqui: BRAPI_TOKEN, senhas etc. chegam como variáveis de
# ambiente na hora de rodar o container (o docker compose lê o arquivo .env).

# ---------------------------------------------------------------- etapa 1: build
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace

# Primeiro só o que define as dependências. Enquanto o pom.xml não mudar, o Docker
# reaproveita esta camada do cache e não baixa todas as dependências de novo.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline

# Depois o código, que muda toda hora.
COPY src src
# Os testes rodam no CI (eles precisam de Docker por causa do Testcontainers).
# Aqui só empacotamos. O jar é separado em camadas: dependências (mudam pouco)
# e classes da aplicação (mudam muito).
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
    && cp target/acoes-fiis-agent-*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# -------------------------------------------------------------- etapa 2: runtime
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Não rode como root: se alguém explorar uma falha na aplicação, fica preso a um usuário sem poderes.
RUN addgroup -S app && adduser -S app -G app

# Uma camada por grupo, da que menos muda para a que mais muda.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER app
EXPOSE 8080

# MaxRAMPercentage: a JVM dimensiona o heap pelo limite de memória do CONTAINER, não da máquina.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

# "exec" faz a JVM virar o processo 1 e receber o SIGTERM do "docker compose down"
# (desligamento gracioso, sem requisições cortadas no meio).
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
