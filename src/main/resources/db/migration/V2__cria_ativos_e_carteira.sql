-- Modelo inicial do domínio: catálogo de ativos (com cotações e proventos) e carteira.
--
-- Convenções adotadas:
--  * Chave primária BIGINT GENERATED ALWAYS AS IDENTITY (padrão SQL; o banco gera o id).
--  * Valores monetários em NUMERIC, nunca em REAL/DOUBLE: ponto flutuante binário
--    não representa 0,10 exatamente, e em dinheiro isso vira centavo sumindo.
--  * Datas de negócio (pregão, data-com) em DATE; instantes técnicos em TIMESTAMPTZ.
--  * Regras que o banco consegue garantir (unicidade, valores positivos, enums)
--    ficam também no banco, como CHECK/UNIQUE. A aplicação valida antes para dar
--    uma mensagem boa; o banco é a última linha de defesa.

-- =========================================================================
-- Módulo "ativo"
-- =========================================================================

CREATE TABLE ativo (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ticker     VARCHAR(12)  NOT NULL,
    nome       VARCHAR(200) NOT NULL,
    tipo       VARCHAR(10)  NOT NULL,
    -- VARCHAR e não CHAR: CHAR completa com espaços e o Hibernate o mapeia diferente.
    cnpj       VARCHAR(14),
    -- Grau de interferência do governo (estatais, economia mista, golden share).
    -- Obrigatório e sem valor padrão: preferimos forçar uma decisão consciente no
    -- cadastro a assumir "PRIVADO" e esconder um risco.
    controle_estatal VARCHAR(20) NOT NULL,
    criado_em  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uk_ativo_ticker UNIQUE (ticker),
    -- Formato B3: 4 letras + 1 ou 2 dígitos (PETR4, ITUB4, TAEE11, HGLG11).
    CONSTRAINT ck_ativo_ticker CHECK (ticker ~ '^[A-Z]{4}[0-9]{1,2}$'),
    CONSTRAINT ck_ativo_tipo   CHECK (tipo IN ('ACAO', 'FII')),
    CONSTRAINT ck_ativo_controle_estatal
        CHECK (controle_estatal IN ('PRIVADO', 'INFLUENCIA_ESTATAL', 'CONTROLE_ESTATAL')),
    CONSTRAINT ck_ativo_cnpj   CHECK (cnpj IS NULL OR cnpj ~ '^[0-9]{14}$')
);

-- Cotação diária (candle OHLC de um pregão).
CREATE TABLE cotacao (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ativo_id    BIGINT        NOT NULL REFERENCES ativo (id),
    data_pregao DATE          NOT NULL,
    abertura    NUMERIC(19, 6) NOT NULL,
    maxima      NUMERIC(19, 6) NOT NULL,
    minima      NUMERIC(19, 6) NOT NULL,
    fechamento  NUMERIC(19, 6) NOT NULL,
    volume      BIGINT        NOT NULL,
    -- De onde veio o dado (ex.: "B3", "manual"). Regra do projeto: nunca inventar
    -- dado financeiro, então todo número precisa ter procedência rastreável.
    fonte       VARCHAR(50)   NOT NULL,

    -- Uma cotação por ativo por pregão. Esse índice também atende a consulta
    -- "cotações do ativo X entre as datas A e B" (colunas na ordem certa).
    CONSTRAINT uk_cotacao_ativo_data UNIQUE (ativo_id, data_pregao),
    CONSTRAINT ck_cotacao_precos CHECK (
        minima > 0
        AND minima <= abertura AND abertura <= maxima
        AND minima <= fechamento AND fechamento <= maxima
    ),
    CONSTRAINT ck_cotacao_volume CHECK (volume >= 0)
);

-- Provento: dividendo, JCP, rendimento de FII ou amortização.
CREATE TABLE provento (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ativo_id        BIGINT         NOT NULL REFERENCES ativo (id),
    tipo            VARCHAR(20)    NOT NULL,
    -- Valor bruto por ação/cota. Escala maior porque proventos costumam ter
    -- muitas casas decimais (ex.: R$ 0,00123456 por ação).
    valor_por_cota  NUMERIC(19, 8) NOT NULL,
    -- Quem tem o ativo no fim do pregão da data-com tem direito ao provento.
    data_com        DATE           NOT NULL,
    -- Pode ser desconhecida no anúncio ("a definir").
    data_pagamento  DATE,
    fonte           VARCHAR(50)    NOT NULL,

    CONSTRAINT uk_provento UNIQUE (ativo_id, tipo, data_com),
    CONSTRAINT ck_provento_tipo  CHECK (tipo IN ('DIVIDENDO', 'JCP', 'RENDIMENTO', 'AMORTIZACAO')),
    CONSTRAINT ck_provento_valor CHECK (valor_por_cota > 0),
    CONSTRAINT ck_provento_datas CHECK (data_pagamento IS NULL OR data_pagamento >= data_com)
);

-- =========================================================================
-- Módulo "carteira"
-- =========================================================================

CREATE TABLE carteira (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome       VARCHAR(100) NOT NULL,
    criada_em  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Controle de concorrência otimista (@Version no JPA): duas compras
    -- simultâneas na mesma carteira não sobrescrevem uma à outra em silêncio.
    versao     BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uk_carteira_nome UNIQUE (nome)
);

CREATE TABLE posicao (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    carteira_id  BIGINT         NOT NULL REFERENCES carteira (id) ON DELETE CASCADE,
    -- O módulo carteira guarda só o id do ativo. A FK garante integridade no banco,
    -- mas o código de carteira não navega para a entidade Ativo (fronteira do módulo).
    ativo_id     BIGINT         NOT NULL REFERENCES ativo (id),
    -- Na B3, ações e cotas de FII são unidades inteiras (o fracionário também).
    quantidade   BIGINT         NOT NULL,
    preco_medio  NUMERIC(19, 6) NOT NULL,

    CONSTRAINT uk_posicao_carteira_ativo UNIQUE (carteira_id, ativo_id),
    CONSTRAINT ck_posicao_quantidade CHECK (quantidade > 0),
    CONSTRAINT ck_posicao_preco      CHECK (preco_medio > 0)
);

-- O PostgreSQL NÃO cria índice automaticamente para chaves estrangeiras.
-- uk_posicao_carteira_ativo já cobre buscas por carteira_id (primeira coluna);
-- falta um para ativo_id ("quais carteiras têm PETR4?" e o DELETE em ativo).
CREATE INDEX ix_posicao_ativo ON posicao (ativo_id);
-- Idem para provento: a UNIQUE começa por ativo_id, então já serve de índice.
