# ADR 0004: Preço-teto e oportunidades de compra

- **Status:** aceito
- **Data:** 2026-11-28

## Contexto

O objetivo do sistema é avisar quando um ativo de qualidade fica barato. Precisamos de: (1) uma estimativa de quanto vale pagar (preço-teto), (2) uma folga sobre essa estimativa (margem de segurança) e (3) a garantia de que um ativo reprovado no filtro de qualidade nunca gera sinal (ADR 0002).

## Decisão

1. **Módulo próprio** (`precoteto`). Depende de `ativo` (proventos, fechamentos), `coleta` (LPA/VPA e preço intradiário, via `LeituraDeMercado`) e `qualidade` (aprovação e VP de FII, via `IndicadoresDeFii`). Ninguém depende dele; o evento `OportunidadeDetectada` é a porta para o futuro módulo de alertas.
2. **Métodos como Strategy** (`MetodoDePrecoTeto`): Bazin e Graham para ações, P/VP para FIIs. Funções puras sobre `InsumosDoAtivo`.
3. **O menor teto vence** entre os métodos calculados. Método sem dados vira `NaoCalculada` com motivo, e não bloqueia os outros.
4. **Bazin com média de 5 anos fechados** (ano sem provento conta zero), dividendos + JCP brutos, sem amortização.
5. **Arredondamento conservador**: teto e margem arredondados para baixo.
6. **Margem = (teto − preço) / teto**, mínimo configurável por tipo (10% ações, 5% FIIs).
7. **Duas rotinas**: recálculo do teto fora do pregão (20h, grava `preco_teto`) e verificação durante o pregão (a cada 15 min, grava `oportunidade`). O filtro de qualidade roda de novo nas duas.
8. **`AtivoAprovado` obrigatório** nos serviços e no construtor de `Oportunidade`. Endpoints de um ativo reprovado respondem 422.
9. **Fail-closed**: sem teto recente, sem cotação recente ou com erro no cálculo, não há sinal.
10. **Agendamento desligado por padrão** (`PRECO_TETO_AGENDAMENTO=true` liga), como a coleta.

## Alternativas consideradas

| Opção | Por que não agora |
|---|---|
| Média ponderada dos métodos | Um Graham otimista "puxaria" o teto para cima. O mínimo é mais simples de explicar e mais conservador. |
| Bazin com os últimos 12 meses (como no livro) | Um dividendo extraordinário inflaria o teto. Se quiser, mude `anos-na-media-de-dividendos` para 1. |
| Calcular o teto a cada verificação | Funciona, mas o teto mudaria no meio do pregão e não teríamos histórico do que foi usado. |
| Uma linha por verificação (a cada 15 min) | Dezenas de linhas iguais por dia. Uma por ativo por pregão, atualizada, basta. |
| Tabela própria de LPA/VPA | A coleta já grava em `indicador_fundamentalista`; duplicar criaria duas verdades. |

## Consequências

- Graham depende da coleta semanal de indicadores; sem ela, a ação fica só com Bazin.
- Com mais de uma instância da aplicação os jobs rodariam em dobro. É inofensivo (gravações idempotentes), mas pede ShedLock no futuro.
- FIIs de papel e de tijolo usam o mesmo P/VP alvo. Um alvo por tipo de FII é uma evolução natural.
