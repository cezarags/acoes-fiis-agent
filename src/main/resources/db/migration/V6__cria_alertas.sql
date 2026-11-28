-- Módulo "alerta": registro de cada alerta de oportunidade, por canal.
-- Guarda os enviados, os que falharam e os suprimidos (intervalo mínimo), para
-- deduplicar e para responder "por que não recebi o alerta?".

CREATE TABLE alerta_enviado (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Sem FK para ativo de propósito: o alerta é um histórico do que foi dito ao usuário,
    -- e o módulo de alertas não depende das tabelas de outro módulo.
    ticker             VARCHAR(12)    NOT NULL,
    data_pregao        DATE           NOT NULL,
    -- Nome do canal (TELEGRAM, EMAIL...). Sem CHECK: um canal novo não deve exigir migration.
    canal              VARCHAR(30)    NOT NULL,
    status             VARCHAR(20)    NOT NULL,
    margem_percentual  NUMERIC(7, 2)  NOT NULL,
    assunto            TEXT           NOT NULL,
    mensagem           TEXT           NOT NULL,
    tentativas         INTEGER        NOT NULL DEFAULT 0,
    -- Motivo da falha ou da supressão (nunca contém token ou senha).
    erro               TEXT,
    criado_em          TIMESTAMPTZ    NOT NULL,
    concluido_em       TIMESTAMPTZ,

    -- Deduplicação garantida pelo banco: um alerta por ativo, por pregão, por canal.
    -- Mesmo que duas threads tentem ao mesmo tempo, só uma consegue inserir.
    CONSTRAINT uk_alerta_ativo_pregao_canal UNIQUE (ticker, data_pregao, canal),
    CONSTRAINT ck_alerta_status CHECK (status IN ('PENDENTE', 'ENVIADO', 'FALHOU', 'SUPRIMIDO')),
    CONSTRAINT ck_alerta_tentativas CHECK (tentativas >= 0),
    CONSTRAINT ck_alerta_concluido CHECK ((status = 'PENDENTE') = (concluido_em IS NULL))
);

-- Intervalo mínimo: "último ENVIADO deste ativo neste canal".
CREATE INDEX ix_alerta_ticker_canal_concluido ON alerta_enviado (ticker, canal, concluido_em DESC)
    WHERE status = 'ENVIADO';

-- Listagem dos mais recentes.
CREATE INDEX ix_alerta_criado_em ON alerta_enviado (criado_em DESC);
