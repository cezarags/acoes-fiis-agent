# ADR 0003: brapi.dev como primeira fonte de dados, atrás de uma porta

- **Status:** aceito
- **Data:** 2026-11-28

## Contexto

Precisamos de cotações (a cada 15 min no pregão e no fechamento), proventos e indicadores fundamentalistas de ações e FIIs da B3, de graça ou quase. Toda informação gravada deve ter a fonte rastreável.

## Opções avaliadas

| Fonte | Custo / limites | Prós | Contras |
|---|---|---|---|
| **brapi.dev** | Grátis: 15 mil req/mês, 1 ativo por chamada, ~30 min de atraso, 3 meses de histórico, sem proventos. Pagos a partir de ~R$ 120/mês. | API REST documentada, focada na B3, cotação + histórico + proventos + indicadores na mesma API, códigos de erro claros. | Atraso de 30 min no grátis; proventos só no pago; empresa pequena (risco de mudar preço ou formato). |
| HG Brasil Finance | Grátis: ~400 req/dia | Simples. | Pouca cobertura de fundamentos; cota diária baixa para 15 min × N ativos. |
| Yahoo Finance | Sem API oficial | Muito dado, global. | Não oficial: pode quebrar ou bloquear a qualquer momento, sem contrato nem suporte. |
| B3 (COTAHIST) | Grátis, oficial | Fonte primária dos preços de fechamento. | Arquivo diário de largura fixa, não serve para intradiário. |
| CVM Dados Abertos | Grátis, oficial | Fonte primária de balanços (DFP/ITR), dá para calcular ROE, dívida etc. | CSVs grandes, exige processamento; não tem preço. |

Os limites da brapi foram lidos na página de preços e na documentação em 28/11/2026. As comparações com HG Brasil e Yahoo vêm em parte de artigos da própria brapi, portanto parciais.

## Decisão

1. Criar a porta `ProvedorDeDadosDeMercado` e fazer os jobs dependerem só dela.
2. Primeira implementação: brapi.dev (API v2), com token por variável de ambiente, limite de taxa do lado do cliente, retentativa com backoff só para falhas temporárias e tradução explícita dos códigos HTTP.

## Consequências

- Trocar ou combinar fontes é escrever outro adaptador. Candidatos naturais: CVM para balanços (o filtro de qualidade precisará de ROE e endividamento, que a brapi gratuita não fornece) e COTAHIST como fonte oficial de fechamento.
- Orçamento de cota no plano gratuito: 33 leituras por dia útil (15 em 15 min, 10h–18h) × 21 dias ≈ 700 requisições por ativo por mês, só de cotação intradiária. Com fechamento, proventos e indicadores, ~750 por ativo. **Cabem cerca de 20 ativos** em 15 mil requisições. Para mais, espaçar a coleta ou assinar um plano.
- Com o atraso de 30 min, metade das leituras de 15 em 15 min repete a anterior; a gravação reconhece e ignora a repetição.
