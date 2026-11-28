# ADR 0002: Filtro de qualidade obrigatório, explicável e fail-closed

- **Status:** aceito
- **Data:** 2026-11-28

## Contexto

O objetivo do sistema é encontrar oportunidades de compra (preço abaixo do preço-teto). Preço baixo sozinho não basta: uma empresa pode estar barata porque está piorando. Regra do usuário: o filtro de qualidade é **obrigatório**, roda antes de qualquer sinal de compra, e um ativo reprovado **nunca** gera alerta de compra.

## Decisão

1. **Módulo próprio** (`qualidade`), com a porta pública `FiltroDeQualidade`.
2. **Um critério por classe** (Strategy). O `AvaliadorDeQualidade` recebe todos por injeção; adicionar um critério não muda código existente.
3. **Resultado explicável**: cada critério devolve situação + motivo com os números usados.
4. **Fail-closed**: `DADOS_INSUFICIENTES` bloqueia como `REPROVADO`. Exceção dentro de um critério também reprova. Sem critérios avaliados, não há aprovação.
5. **Passaporte `AtivoAprovado`**: só o filtro consegue criá-lo. O módulo de preço-teto vai exigir esse tipo como parâmetro, então o compilador impede pular o filtro.
6. **Estatal é alerta, não reprovação** (configurável com `qualidade.bloquear-controle-estatal`).
7. **Limites em configuração**, validados na subida da aplicação.
8. **Números brutos no banco, indicadores calculados em Java** (ROE, margem, dívida/EBITDA, P/VP), como exige a especificação.
9. **Sem cache**: o filtro é recalculado a cada chamada.

## Alternativas consideradas

| Opção | Por que não agora |
|---|---|
| Score ponderado (0 a 100) | Uma nota alta em ROE poderia compensar um prejuízo, que é justamente o que queremos evitar. Critérios eliminatórios são mais conservadores e mais fáceis de explicar. Um score pode vir depois para **ordenar** os aprovados. |
| Motor de regras (Drools, regras em banco) | Complexidade alta para 12 regras. Classes Java são testáveis, tipadas e revisáveis em PR. |
| Gravar o resultado diário | Útil para auditoria e histórico, mas exige decidir quando invalidar. Fica para quando existir o job diário. |
| Campos de perfil (setor, segmento) na entidade `Ativo` | Hoje só a qualidade os usa. Promovemos quando o valuation precisar. |

## Consequências

- Ativos novos começam reprovados até alguém cadastrar perfil, demonstrativos e proventos. É intencional.
- "Qualidade dos imóveis" de FII (localização, padrão) não é medida; usamos a concentração como aproximação objetiva.
- Avaliar todos os ativos faz algumas consultas por ativo. Para dezenas de ativos é irrelevante; para milhares, carregar em lote.
