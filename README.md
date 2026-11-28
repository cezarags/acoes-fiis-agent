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

## Coleta automática de dados

O módulo `coleta` busca dados de mercado em fontes públicas e grava no banco, sempre com a coluna `fonte`. A fonte inicial é a [brapi.dev](https://brapi.dev) (ver [ADR 0003](docs/adr/0003-fonte-de-dados-de-mercado.md)).

| Job | Quando (America/Sao_Paulo) | Onde grava |
|---|---|---|
| Cotações intradiárias | a cada 15 min, 10h às 18h, dias úteis | `cotacao_intradiaria` |
| Fechamento diário | 19h, dias úteis (últimos 7 dias, idempotente) | `cotacao` |
| Proventos | todo dia, 7h | `provento` |
| Indicadores | sábado, 8h (só ações) | `indicador_fundamentalista` |

Os jobs ficam **desligados por padrão**. Para ligar:

```bash
export COLETA_AGENDAMENTO=true
export BRAPI_TOKEN='<token gratuito da brapi>'   # sem token, só PETR4, VALE3, MGLU3 e ITUB4
export COLETA_FERIADOS='2026-12-24,2026-12-25,2026-12-31'
./mvnw spring-boot:run
```

No plano gratuito da brapi, **proventos não estão incluídos**: o job registra no log que o plano recusou e para, sem gastar cota.

## API

Todos os endpoints em `/api` exigem HTTP Basic (`-u admin:local-dev-password` no profile local).

| Método | Rota | O que faz |
|---|---|---|
| POST | `/api/ativos` | Cadastra ação ou FII (`controleEstatal` obrigatório) |
| GET | `/api/ativos?tipo=FII` | Lista ativos, com filtro opcional por tipo |
| GET | `/api/ativos/{ticker}` | Detalha um ativo, com alertas |
| POST/GET | `/api/ativos/{ticker}/cotacoes` | Registra / lista cotações (`?de=&ate=`, padrão últimos 30 dias) |
| POST/GET | `/api/ativos/{ticker}/proventos` | Registra / lista proventos |
| POST | `/api/carteiras` | Cria carteira |
| GET | `/api/carteiras`, `/api/carteiras/{id}` | Lista / detalha carteiras com posições |
| POST | `/api/carteiras/{id}/compras` | Registra compra e recalcula preço médio |
| POST | `/api/carteiras/{id}/vendas` | Registra venda (preço médio não muda) |

Exemplo:

```bash
curl -u admin:local-dev-password -H 'Content-Type: application/json' \
  -d '{"ticker":"PETR4","nome":"Petrobras PN","tipo":"ACAO","controleEstatal":"CONTROLE_ESTATAL"}' \
  http://localhost:8080/api/ativos
```

Erros seguem o formato Problem Details (RFC 9457): `400` dado inválido, `404` não encontrado, `409` conflito/duplicado, `422` regra de negócio violada.

## Estrutura

```
src/main/java/br/com/acoesfiis/
├── AcoesFiisApplication.java   # ponto de entrada
├── ativo/                      # catálogo de ativos, cotações e proventos
├── carteira/                   # carteira e posições (preço médio)
└── shared/                     # código transversal
    ├── exception/              # exceções de domínio → status HTTP
    ├── security/SecurityConfig.java
    └── web/ApiExceptionHandler.java
src/main/resources/
├── application.yml             # configuração comum
├── application-local.yml       # Postgres do docker compose
├── application-neon.yml        # Postgres gerenciado (Neon)
└── db/migration/               # migrações Flyway (V1__, V2__, ...)
```

Cada módulo de negócio (ativos, carteira, dividendos, valuation...) será um pacote irmão de `shared`. Veja [docs/adr/0001-monolito-modular.md](docs/adr/0001-monolito-modular.md).
