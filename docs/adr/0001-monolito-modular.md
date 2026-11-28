# ADR 0001: Monolito modular com pacotes por funcionalidade

- **Status:** aceito
- **Data:** 2026-11-28

## Contexto

A especificação prevê 13 módulos (ativos, coleta de dados, análise fundamentalista, valuation, carteira, dividendos, IA, alertas, backtesting...). O sistema começa para uso pessoal, mas deve estar preparado para uma futura comercialização. A regra geral é evitar complexidade desnecessária.

## Decisão

Um único deploy (monolito), organizado em **pacotes por funcionalidade** dentro de `br.com.acoesfiis`:

```
br.com.acoesfiis
├── shared      # transversal: segurança, configuração, utilidades
├── ativo       # (futuro)
├── carteira    # (futuro)
└── ...
```

Cada módulo expõe uma API pública pequena e esconde o restante. Um módulo não acessa as tabelas de outro diretamente.

Os pacotes futuros não são criados agora: um pacote vazio não documenta nada e envelhece mal.

## Alternativas consideradas

| Opção | Por que não agora |
|---|---|
| Microsserviços | Custo operacional alto (vários deploys, rede, observabilidade distribuída) para um time de uma pessoa e sem necessidade de escalar partes isoladamente. |
| Pacotes por camada (`controller/`, `service/`, `repository/`) | Espalha cada funcionalidade por todo o projeto e não cria fronteiras entre módulos; com 13 módulos isso vira um emaranhado. |
| Multi-módulo Maven | Fronteiras mais fortes, porém mais configuração. Pode ser adotado depois, quando as fronteiras estiverem estáveis. |

## Consequências

- Simples de rodar, testar e implantar (um jar, um banco).
- Fronteiras dependem de disciplina. Se começarem a ser violadas, podemos adicionar Spring Modulith ou ArchUnit para verificá-las em teste.
- Se um módulo precisar escalar sozinho (ex.: coleta de dados), ele já está isolado o suficiente para ser extraído.
