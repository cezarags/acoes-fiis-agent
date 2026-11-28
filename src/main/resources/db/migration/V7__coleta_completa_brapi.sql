-- Coleta completa da brapi (API v2): câmbio, indicadores macroeconômicos e FIIs automáticos.
-- (A V6 é do módulo de alertas, criada em paralelo.)

-- A coleta automática de FIIs traz o valor patrimonial por cota, mas não traz a maior
-- exposição (maior imóvel, inquilino ou devedor). NULL = "esta fonte não informou";
-- o critério de concentração procura o relatório mais recente que tenha o dado.
ALTER TABLE indicador_fii ALTER COLUMN maior_exposicao_percentual DROP NOT NULL;

-- Cotação de pares de moedas (PTAX do Banco Central, via brapi).
CREATE TABLE cotacao_cambio (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Formato ORIGEM-DESTINO, como USD-BRL.
    par             VARCHAR(15)    NOT NULL,
    compra          NUMERIC(19, 6) NOT NULL,
    venda           NUMERIC(19, 6) NOT NULL,
    -- Instante da cotação segundo a fonte; coletada_em é quando lemos.
    momento_cotacao TIMESTAMPTZ    NOT NULL,
    coletada_em     TIMESTAMPTZ    NOT NULL,
    fonte           VARCHAR(50)    NOT NULL,

    -- Ler duas vezes a mesma cotação não duplica. Também é o índice de "último USD-BRL".
    CONSTRAINT uk_cotacao_cambio UNIQUE (par, momento_cotacao, fonte),
    CONSTRAINT ck_cotacao_cambio_positiva CHECK (compra > 0 AND venda > 0)
);

-- Último valor de séries macroeconômicas (Selic, CDI, IPCA...).
CREATE TABLE indicador_macro (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Código da série na fonte, como selic ou ipca.
    serie           VARCHAR(30)    NOT NULL,
    data_referencia DATE           NOT NULL,
    -- Sem CHECK de positivo: IPCA de um mês pode ser negativo (deflação).
    valor           NUMERIC(19, 8) NOT NULL,
    -- Cada série tem a sua: percentPerYear, percentPerMonth, percentPerDay, index...
    unidade         VARCHAR(30),
    fonte           VARCHAR(50)    NOT NULL,
    coletado_em     TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT uk_indicador_macro UNIQUE (serie, data_referencia, fonte)
);
