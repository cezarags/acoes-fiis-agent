-- Tabelas do módulo "coleta": dados que chegam automaticamente das fontes externas.
--
-- Candles diários e proventos continuam nas tabelas do módulo "ativo" (cotacao e
-- provento), que já têm a coluna "fonte". Aqui ficam só os dados novos.

-- Fotografia do preço durante o pregão (a cada 15 min). Alimenta os alertas de
-- "caiu abaixo do preço-teto". Não é um candle: não tem abertura/máxima/mínima.
CREATE TABLE cotacao_intradiaria (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ativo_id         BIGINT         NOT NULL REFERENCES ativo (id),
    preco            NUMERIC(19, 6) NOT NULL,
    -- Instante do negócio segundo a fonte.
    momento_cotacao  TIMESTAMPTZ    NOT NULL,
    -- Instante em que lemos. coletada_em - momento_cotacao = atraso da fonte.
    coletada_em      TIMESTAMPTZ    NOT NULL,
    fonte            VARCHAR(50)    NOT NULL,

    -- A mesma leitura (mesmo ativo, mesmo instante, mesma fonte) só entra uma vez.
    -- Também serve de índice para "últimas cotações do ativo X".
    CONSTRAINT uk_cotacao_intradiaria UNIQUE (ativo_id, momento_cotacao, fonte),
    CONSTRAINT ck_cotacao_intradiaria_preco CHECK (preco > 0)
);

-- Indicadores fundamentalistas, uma linha por ativo por coleta semanal.
-- Todas as colunas de valor aceitam NULL: NULL = "a fonte não informou", nunca zero.
-- Percentuais em fração (0.03 = 3%), como a fonte publica.
CREATE TABLE indicador_fundamentalista (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ativo_id                    BIGINT         NOT NULL REFERENCES ativo (id),
    data_referencia             DATE           NOT NULL,
    preco_lucro                 NUMERIC(19, 8),
    preco_valor_patrimonial     NUMERIC(19, 8),
    valor_patrimonial_por_acao  NUMERIC(19, 8),
    lucro_por_acao              NUMERIC(19, 8),
    dividend_yield              NUMERIC(19, 8),
    margem_liquida              NUMERIC(19, 8),
    ev_ebitda                   NUMERIC(19, 8),
    -- Valor de mercado passa de centenas de bilhões: precisa de mais dígitos inteiros.
    valor_de_mercado            NUMERIC(24, 2),
    fonte                       VARCHAR(50)    NOT NULL,
    coletado_em                 TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT uk_indicador_fundamentalista UNIQUE (ativo_id, data_referencia, fonte)
);
