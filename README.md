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
| Proventos (ações e FIIs) | todo dia, 7h | `provento` |
| Indicadores macro | todo dia, 7h30 | `indicador_macro` |
| Indicadores de ações | sábado, 8h | `indicador_fundamentalista` |
| Indicadores de FIIs (VP por cota) | sábado, 8h30 | `indicador_fii` |
| Demonstrativos anuais | sábado, 9h | `demonstrativo_anual` |
| Câmbio | 13h30, dias úteis | `cotacao_cambio` |

Rotas usadas, lotes e o que cada plano cobre: [ADR 0006](docs/adr/0006-brapi-v2-em-lote.md).

### Onde fica o token da brapi

Crie o token em [brapi.dev/dashboard](https://brapi.dev/dashboard) e guarde **só** na variável de ambiente `BRAPI_TOKEN` (também aceitamos `BRAPI_API_KEY`, o nome dos SDKs oficiais). Nunca no código, no `application.yml`, no frontend ou no Git. Ele vai no cabeçalho `Authorization: Bearer`.

```bash
cp .env.example .env            # o .env está no .gitignore
# edite o .env: BRAPI_TOKEN=... e BRAPI_ATIVOS_POR_REQUISICAO (1 no gratuito, 10 no Startup, 20 no Pro)
set -a; source .env; set +a     # o Spring não lê o .env sozinho
export COLETA_AGENDAMENTO=true
./mvnw spring-boot:run
```

Para conferir o token sem subir a aplicação: `scripts/testar-brapi.sh` (consulta PETR4 e VALE3 em cada rota e mostra o status HTTP).

No plano gratuito, **proventos, demonstrativos, câmbio e macro não estão incluídos**: o job registra no log que o plano recusou (HTTP 403) e para, sem gastar cota.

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
| PUT | `/api/ativos/{ticker}/perfil-de-analise` | Define setor e segmento (ação) ou tipo (FII) |
| POST/GET | `/api/ativos/{ticker}/demonstrativos` | Registra / lista números anuais de uma ação |
| POST | `/api/ativos/{ticker}/indicadores-fii` | Registra VP, vacância e concentração de um FII |
| GET | `/api/ativos/{ticker}/qualidade` | Roda o filtro de qualidade e explica cada critério |
| GET | `/api/qualidade` | Roda o filtro para todos os ativos |
| GET | `/api/ativos/{ticker}/preco-teto` | Calcula o preço-teto agora, com a memória de cada método (422 se reprovado) |
| GET | `/api/precos-teto` | Último teto gravado de cada ativo |
| POST | `/api/precos-teto/recalculo` | Recalcula e grava os tetos dos ativos aprovados (o que o job das 20h faz) |
| GET | `/api/ativos/{ticker}/oportunidade` | Compara cotação atual e teto, sem gravar (422 se reprovado) |
| POST | `/api/oportunidades/verificacao` | Verifica todos os aprovados e registra as oportunidades |
| GET | `/api/oportunidades?desde=AAAA-MM-DD` | Oportunidades registradas (padrão: últimos 30 dias) |
| GET | `/api/alertas` | Últimos 50 alertas (enviados, falhos e suprimidos, com o motivo) |
| GET | `/api/alertas/canais` | Canais de alerta ligados nesta instância |
| POST | `/api/alertas/teste` | Manda uma mensagem de teste por cada canal ligado |

Exemplo:

```bash
curl -u admin:local-dev-password -H 'Content-Type: application/json' \
  -d '{"ticker":"PETR4","nome":"Petrobras PN","tipo":"ACAO","controleEstatal":"CONTROLE_ESTATAL"}' \
  http://localhost:8080/api/ativos
```

### Filtro de qualidade

Todo sinal de compra futuro passa antes pelo filtro de qualidade. Um ativo é aprovado só se **nenhum** critério for `REPROVADO` ou `DADOS_INSUFICIENTES` (falta de dado reprova). Controle estatal aparece como `ALERTA`. Os limites ficam em `application.yml`, no bloco `qualidade:`. Veja [docs/adr/0002-filtro-de-qualidade.md](docs/adr/0002-filtro-de-qualidade.md).

### Preço-teto e oportunidades

Só ativos **aprovados** no filtro de qualidade têm preço-teto e podem virar oportunidade. Métodos: Bazin (dividendo médio de 5 anos / 6%) e Graham (raiz de 22,5 x LPA x VPA) para ações, com o **menor** dos dois adotado; P/VP (VP por cota x 1,00) para FIIs. Oportunidade = preço abaixo do teto com margem de segurança mínima (10% ações, 5% FIIs). Parâmetros no bloco `preco-teto:` do `application.yml`; detalhes em [docs/adr/0004-preco-teto-e-oportunidades.md](docs/adr/0004-preco-teto-e-oportunidades.md).

| Job | Quando (America/Sao_Paulo) | O que faz |
|---|---|---|
| Recálculo de preços-teto | 20h, dias úteis | grava `preco_teto` dos aprovados |
| Verificação de oportunidades | a cada 15 min, 10h05 às 18h50, dias úteis | grava `oportunidade` (uma por ativo por pregão) |

Também desligados por padrão: `export PRECO_TETO_AGENDAMENTO=true`.

### Alertas de oportunidade (Telegram e e-mail)

Quando um ativo aprovado vira oportunidade pela primeira vez no pregão, o módulo `alerta` envia uma mensagem com cotação, preço-teto, margem de segurança, o resumo do filtro de qualidade e, em destaque, os alertas de risco (como controle estatal). Cada ativo é alertado no máximo uma vez por pregão e por canal, e depois fica em silêncio por `ALERTAS_INTERVALO_MINIMO` (padrão 72h). Tudo fica registrado em `alerta_enviado`. Detalhes em [docs/adr/0005-alertas-de-oportunidade.md](docs/adr/0005-alertas-de-oportunidade.md).

Os dois canais nascem **desligados**. Para o Telegram:

1. No Telegram, abra uma conversa com **@BotFather**, envie `/newbot`, escolha um nome e um usuário terminado em `bot`. Ele responde com o **token** (algo como `123456789:AAE...`). Trate-o como senha.
2. Abra a conversa com o seu bot novo e mande qualquer mensagem (ex.: `oi`). Sem isso o bot não pode falar com você.
3. Descubra o **chat id** abrindo no navegador `https://api.telegram.org/bot<TOKEN>/getUpdates` e procurando `"chat":{"id":...}`. Para um grupo, adicione o bot ao grupo, mande uma mensagem lá e repita (o id de grupo é negativo).
4. Ligue o canal e teste:

```bash
export TELEGRAM_HABILITADO=true
export TELEGRAM_BOT_TOKEN='<token do BotFather>'
export TELEGRAM_CHAT_ID='<chat id>'
./mvnw spring-boot:run
curl -u admin:local-dev-password -X POST http://localhost:8080/api/alertas/teste
```

Para o e-mail, `EMAIL_HABILITADO=true`, `EMAIL_REMETENTE`, `EMAIL_DESTINATARIOS` (separados por vírgula) e o SMTP em `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME` e `SPRING_MAIL_PASSWORD` (no Gmail, use uma *senha de app*). Veja o `.env.example`.

Erros seguem o formato Problem Details (RFC 9457): `400` dado inválido, `404` não encontrado, `409` conflito/duplicado, `422` regra de negócio violada.

## Estrutura

```
src/main/java/br/com/acoesfiis/
├── AcoesFiisApplication.java   # ponto de entrada
├── ativo/                      # catálogo de ativos, cotações e proventos
├── carteira/                   # carteira e posições (preço médio)
├── qualidade/                  # filtro de qualidade (obrigatório antes de qualquer sinal de compra)
├── coleta/                     # coleta automática de dados de mercado
├── precoteto/                  # preço-teto (Bazin, Graham, P/VP) e oportunidades de compra
├── alerta/                     # alertas de oportunidade (Telegram, e-mail)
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
