# ADR 0005: Alertas de oportunidade (Telegram e e-mail)

- **Status:** aceito
- **Data:** 2026-11-28

## Contexto

O módulo `precoteto` publica `OportunidadeDetectada` na primeira vez em que um ativo aprovado fica abaixo do teto num pregão (ADR 0004). Falta avisar o usuário. Requisitos: mais de um canal, nenhum alerta repetido, nenhuma falha de envio derrubando o job, alerta estatal sempre visível, segredos fora do código, testes sem rede.

## Decisão

1. **Módulo próprio** (`alerta`), que depende de `precoteto` só pelo evento. Ninguém depende dele.
2. **Porta `CanalDeNotificacao`** com dois adaptadores: `TelegramCanal` (Bot API, `sendMessage`) e `EmailCanal` (Spring Mail/SMTP). Cada um é um bean condicional (`alertas.telegram.habilitado`, `alertas.email.habilitado`); o despachante recebe a lista dos que existem.
3. **`@TransactionalEventListener(AFTER_COMMIT)`**: só alertamos o que foi gravado. Rollback = nenhum alerta.
4. **Fila própria em memória** (1 thread, capacidade limitada): o envio não atrasa o job de oportunidades.
5. **Deduplicação** pela chave única `(ticker, data_pregao, canal)` em `alerta_enviado`, e **intervalo mínimo por ativo e canal** (padrão 72h). Os suprimidos também são gravados, com o motivo.
6. **Envio fora de transação**: reserva (PENDENTE) e conclusão (ENVIADO/FALHOU) são duas transações curtas `REQUIRES_NEW`; a chamada de rede fica entre elas.
7. **Retry com backoff exponencial** só para falhas temporárias (rede, 5xx, 429 com `retry_after`). Falha permanente (token, chat, senha) não é repetida. O envio nunca lança exceção para quem chamou.
8. **Texto puro**, igual nos dois canais, com os alertas de risco antes do resumo do filtro.
9. **Segredos só em variáveis de ambiente**; validação faz a aplicação não subir com um canal ligado e incompleto; o token não aparece em `toString`, logs nem na coluna `erro`.

## Alternativas consideradas

| Opção | Por que não agora |
|---|---|
| Chamar o Telegram direto do `OportunidadeService` | Acoplaria valuation a notificação; um Telegram fora do ar faria rollback da oportunidade. |
| `@Async` + `@EnableAsync` | Funciona, mas é global e esconde o executor. Um executor explícito do módulo deixa a fila, o tamanho e o desligamento visíveis. |
| Transactional Outbox (gravar o alerta na transação da oportunidade e um job enviar os pendentes) | É o caminho para não perder alertas se a aplicação cair com a fila cheia. Mais peças (job, polling, limpeza) para um uso pessoal. Fica como evolução. |
| Kafka/RabbitMQ/SQS | Um único processo, poucos alertas por dia: um broker seria infraestrutura sem problema para resolver. |
| Spring Retry / Resilience4j | O comportamento cabe em ~40 linhas testáveis. Se precisarmos de circuit breaker, migramos. |
| Mensagem em HTML/Markdown no Telegram | Exige escapar caracteres vindos dos motivos do filtro; um `_` ou `<` esquecido faz o Telegram recusar a mensagem (HTTP 400). |

## Consequências

- Alertas na fila se perdem se a aplicação cair; os que estavam no meio do envio ficam `PENDENTE` (visíveis em `/api/alertas`).
- Uma falha de envio não é repetida no mesmo pregão (o evento só sai uma vez por pregão); no pregão seguinte, se o ativo ainda for oportunidade, o canal tenta de novo, porque o intervalo mínimo só conta envios com sucesso.
- Canal novo = um adaptador + um bean condicional, sem mudar despachante, registro ou migração.
