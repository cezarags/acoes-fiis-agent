# acoes-fiis-agent

Plataforma de inteligência financeira para ações e FIIs da B3. Este repositório contém, por enquanto, apenas o **esqueleto do backend**: a infraestrutura sobre a qual os módulos de negócio serão construídos.

## Stack

- Java 21, Spring Boot 3.5, Maven (via Maven Wrapper)
- Spring Web, Spring Data JPA, Spring Security, Spring Boot Actuator
- PostgreSQL 17 + Flyway
- Testes: JUnit 5, Spring Boot Test, Testcontainers

## Pré-requisitos

- JDK 21
- Docker (para o banco local e para os testes)

Não é preciso instalar o Maven: use `./mvnw` (Linux/macOS) ou `mvnw.cmd` (Windows).

## Rodando localmente

```bash
cp .env.example .env          # opcional: os valores padrão já funcionam
docker compose up -d          # sobe o PostgreSQL
./mvnw spring-boot:run        # sobe a API no profile "local"
```

Teste o health check:

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP",...}

curl -u admin:local-dev-password http://localhost:8080/actuator/health
# mostra também o status do banco
```

## Rodando com o Neon

```bash
export SPRING_PROFILES_ACTIVE=neon
export NEON_DATABASE_URL='jdbc:postgresql://<host>.neon.tech/<db>?sslmode=require'
export NEON_DATABASE_USER='<usuario>'
export NEON_DATABASE_PASSWORD='<senha>'
export APP_PASSWORD='<senha-forte-da-api>'
./mvnw spring-boot:run
```

Se alguma dessas variáveis faltar, a aplicação **falha ao subir** de propósito.

## Testes

```bash
./mvnw verify
```

Os testes sobem um PostgreSQL real em Docker (Testcontainers), então o Docker precisa estar rodando.

## Estrutura

```
src/main/java/br/com/acoesfiis/
├── AcoesFiisApplication.java   # ponto de entrada
└── shared/                     # código transversal (segurança, configs)
    └── security/SecurityConfig.java
src/main/resources/
├── application.yml             # configuração comum
├── application-local.yml       # Postgres do docker compose
├── application-neon.yml        # Postgres gerenciado (Neon)
└── db/migration/               # migrações Flyway (V1__, V2__, ...)
```

Cada módulo de negócio (ativos, carteira, dividendos, valuation...) será um pacote irmão de `shared`. Veja [docs/adr/0001-monolito-modular.md](docs/adr/0001-monolito-modular.md).
