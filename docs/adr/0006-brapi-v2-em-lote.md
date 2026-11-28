# ADR 0006: brapi v2 completa, em lote

- **Status:** aceito
- **Data:** 2026-11-28
- **Complementa:** [ADR 0003](0003-fonte-de-dados-de-mercado.md)

## Contexto

O adaptador da brapi (PR #4) foi escrito pela documentação, sem chamar a API real, e pedia um ativo por chamada. Faltavam dados que o resto do sistema precisa: demonstrativos anuais para o filtro de qualidade, valor patrimonial por cota dos FIIs para o P/VP, câmbio e indicadores macro.

Em 28/11/2026 lemos `https://brapi.dev/llms.txt`, `https://brapi.dev/openapi.json` e `https://brapi.dev/pricing.md`, e chamamos a API de verdade no sandbox (sem token) com PETR4, VALE3, MXRF11 e HGLG11.

## Decisão

1. Uma rota `/api/v2` específica por dado, sempre com o parâmetro `symbols` (vários tickers por chamada):

   | Dado | Rota | Grava em |
   |---|---|---|
   | Cotação | `/api/v2/stocks/quote` | `cotacao_intradiaria` |
   | Histórico | `/api/v2/stocks/historical` | `cotacao` |
   | Proventos de ações | `/api/v2/stocks/dividends` | `provento` |
   | Proventos de FIIs | `/api/v2/fii/dividends` | `provento` |
   | Indicadores de ações | `/api/v2/stocks/statistics` | `indicador_fundamentalista` |
   | Demonstrativos | `/api/v2/stocks/income-statement` + `/balance-sheet` | `demonstrativo_anual` |
   | Indicadores de FIIs | `/api/v2/fii/indicators` | `indicador_fii` |
   | Câmbio | `/api/v2/currency` | `cotacao_cambio` |
   | Macro | `/api/v2/macro/latest` | `indicador_macro` |

2. Tamanho do lote configurável (`BRAPI_ATIVOS_POR_REQUISICAO`, padrão 1). Quem divide em lotes é o `ColetaService`, para isolar falhas por lote.
3. 404 num lote com vários tickers: repetimos um a um, para não perder os outros por causa de um ticker inválido.
4. 429 com `Retry-After` maior que a espera máxima (30 s) interrompe o job em vez de dormir.
5. `indicador_fii.maior_exposicao_percentual` passa a aceitar nulo (V7). Os critérios de vacância e concentração usam o relatório mais recente **que tenha** o dado.
6. Dívida líquida = empréstimos e debêntures (curto e longo prazo) menos caixa e aplicações de curto prazo. Arrendamentos (IFRS 16) ficam de fora.

## O que cada plano cobre (pricing.md de 24/11/2026)

| Dado | Gratuito | Startup | Pro |
|---|---|---|---|
| Ativos por chamada | 1 | 10 | 20 |
| Cotação e histórico | sim (3 meses) | sim (1 ano) | sim (10+ anos) |
| Proventos | **não** | 1 ano | 10+ anos |
| Demonstrativos | **não** | anuais | anuais e trimestrais |
| Câmbio e macro | **não** | sim | sim |
| FIIs detalhados | **não** | **não** | sim |

No plano gratuito, os jobs de proventos, demonstrativos, câmbio e macro recebem 403, registram o motivo no log e param. Não sabemos ao certo se `/api/v2/fii/indicators` conta como "FIIs detalhados" (só Pro): o sandbox respondeu, mas o sandbox não diz qual plano exige. Se vier 403, o job para do mesmo jeito.

## Consequências

- Com o plano Startup, 30 ativos custam 3 requisições por rodada em vez de 30.
- O filtro de qualidade e o preço-teto passam a receber dados automaticamente. Um FII continua sem aprovação até alguém cadastrar a concentração (relatório gerencial): o filtro é obrigatório e conservador.
- A V7 depende da V6 (alertas). Ambientes que já rodaram a V7 sem a V6 precisariam de `outOfOrder`; na prática a V6 já está na main.
- Diferença encontrada: o dicionário da brapi diz que `dividendYield12m` é "%", mas a resposta real traz fração (0.1328 = 13,28%). Tratamos como fração, igual aos outros percentuais.
