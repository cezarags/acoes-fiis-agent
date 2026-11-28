-- Módulo "precoteto": preço-teto (valuation) e oportunidades de compra.
-- Mesmas convenções das migrations anteriores: NUMERIC para valores e CHECK para o
-- que o banco consegue garantir. Os insumos (proventos, LPA/VPA, VP de FII, cotações)
-- já existem em outras tabelas; aqui só guardamos o que este módulo calcula.

-- "Fotografia" diária do preço-teto de cada ativo aprovado no filtro de qualidade.
-- Guardamos cada método separado (para o usuário comparar) e o teto final adotado.
CREATE TABLE preco_teto (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ativo_id           BIGINT         NOT NULL REFERENCES ativo (id),
    data_calculo       DATE           NOT NULL,
    -- Nulo quando nenhum método pôde ser calculado (a memória explica por quê).
    preco_teto         NUMERIC(19, 2),
    metodo             VARCHAR(40),
    teto_bazin         NUMERIC(19, 2),
    teto_graham        NUMERIC(19, 2),
    teto_pvp           NUMERIC(19, 2),
    -- Memória de cálculo legível: fórmula e números usados por cada método.
    memoria            TEXT           NOT NULL,
    calculado_em       TIMESTAMPTZ    NOT NULL,

    -- Um cálculo por ativo por dia; recalcular no mesmo dia substitui. A UNIQUE também
    -- serve de índice para "último teto do ativo X" (ativo_id é a 1ª coluna).
    CONSTRAINT uk_preco_teto_ativo_data UNIQUE (ativo_id, data_calculo),
    CONSTRAINT ck_preco_teto_positivo CHECK (preco_teto IS NULL OR preco_teto > 0),
    CONSTRAINT ck_preco_teto_metodo CHECK (metodo IS NULL
        OR metodo IN ('BAZIN', 'GRAHAM', 'PRECO_SOBRE_VALOR_PATRIMONIAL')),
    CONSTRAINT ck_preco_teto_metodo_coerente CHECK ((preco_teto IS NULL) = (metodo IS NULL))
);

-- Oportunidade de compra detectada: cotação abaixo do teto com a margem mínima.
CREATE TABLE oportunidade (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ativo_id           BIGINT         NOT NULL REFERENCES ativo (id),
    ticker             VARCHAR(12)    NOT NULL,
    data_pregao        DATE           NOT NULL,
    preco              NUMERIC(19, 6) NOT NULL,
    preco_teto         NUMERIC(19, 2) NOT NULL,
    metodo             VARCHAR(40)    NOT NULL,
    margem_percentual  NUMERIC(7, 2)  NOT NULL,
    -- Alertas do filtro de qualidade (ex.: controle estatal), um por linha.
    alertas            TEXT           NOT NULL,
    registrada_em      TIMESTAMPTZ    NOT NULL,
    atualizada_em      TIMESTAMPTZ    NOT NULL,

    -- A verificação roda várias vezes por pregão: uma oportunidade por ativo por pregão,
    -- atualizada a cada verificação, em vez de dezenas de linhas repetidas.
    CONSTRAINT uk_oportunidade_ativo_pregao UNIQUE (ativo_id, data_pregao),
    CONSTRAINT ck_oportunidade_precos CHECK (preco > 0 AND preco_teto > 0 AND preco < preco_teto),
    CONSTRAINT ck_oportunidade_margem CHECK (margem_percentual >= 0 AND margem_percentual < 100)
);

-- "Oportunidades desde a data X", do pregão mais recente para o mais antigo.
CREATE INDEX ix_oportunidade_data_pregao ON oportunidade (data_pregao DESC);
