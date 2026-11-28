-- Módulo "qualidade": dados que alimentam o filtro de qualidade.
-- Mesmas convenções da V2: NUMERIC para valores, CHECK para o que o banco garante,
-- e "fonte" obrigatória (nenhum número sem procedência).

-- Classificação que muda quais critérios se aplicam. Um perfil por ativo.
CREATE TABLE perfil_de_analise (
    ativo_id          BIGINT      PRIMARY KEY REFERENCES ativo (id),
    setor             VARCHAR(30),
    segmento_listagem VARCHAR(20),
    tipo_fii          VARCHAR(20),
    atualizado_em     TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_perfil_setor CHECK (setor IS NULL OR setor IN ('EMPRESA_NAO_FINANCEIRA', 'BANCO')),
    CONSTRAINT ck_perfil_segmento CHECK (segmento_listagem IS NULL
        OR segmento_listagem IN ('NOVO_MERCADO', 'NIVEL_2', 'NIVEL_1', 'TRADICIONAL')),
    CONSTRAINT ck_perfil_tipo_fii CHECK (tipo_fii IS NULL
        OR tipo_fii IN ('TIJOLO', 'PAPEL', 'HIBRIDO', 'FUNDO_DE_FUNDOS')),
    -- Ou é perfil de ação (setor + segmento), ou de FII (tipo_fii). Nunca os dois.
    CONSTRAINT ck_perfil_acao_ou_fii CHECK (
        (setor IS NOT NULL AND segmento_listagem IS NOT NULL AND tipo_fii IS NULL)
        OR (setor IS NULL AND segmento_listagem IS NULL AND tipo_fii IS NOT NULL)
    )
);

-- Números anuais de uma empresa. Guardamos o bruto; ROE e margens são calculados em Java.
CREATE TABLE demonstrativo_anual (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ativo_id           BIGINT         NOT NULL REFERENCES ativo (id),
    ano                INTEGER        NOT NULL,
    receita_liquida    NUMERIC(20, 2),
    lucro_liquido      NUMERIC(20, 2) NOT NULL,
    -- Pode ser negativo (passivo a descoberto). O critério de ROE trata esse caso.
    patrimonio_liquido NUMERIC(20, 2) NOT NULL,
    ebitda             NUMERIC(20, 2),
    divida_liquida     NUMERIC(20, 2),
    indice_basileia    NUMERIC(7, 4),
    fonte              VARCHAR(50)    NOT NULL,

    -- Também serve de índice para "demonstrativos do ativo X" (ativo_id é a 1ª coluna).
    CONSTRAINT uk_demonstrativo_ativo_ano UNIQUE (ativo_id, ano),
    CONSTRAINT ck_demonstrativo_ano CHECK (ano BETWEEN 1990 AND 2100),
    CONSTRAINT ck_demonstrativo_receita CHECK (receita_liquida IS NULL OR receita_liquida > 0),
    CONSTRAINT ck_demonstrativo_basileia CHECK (indice_basileia IS NULL OR indice_basileia >= 0)
);

-- Indicadores de um FII numa data (relatório gerencial / informe mensal).
CREATE TABLE indicador_fii (
    id                         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ativo_id                   BIGINT         NOT NULL REFERENCES ativo (id),
    data_referencia            DATE           NOT NULL,
    valor_patrimonial_por_cota NUMERIC(19, 6) NOT NULL,
    vacancia_fisica_percentual NUMERIC(7, 4),
    maior_exposicao_percentual NUMERIC(7, 4)  NOT NULL,
    fonte                      VARCHAR(50)    NOT NULL,

    CONSTRAINT uk_indicador_fii_ativo_data UNIQUE (ativo_id, data_referencia),
    CONSTRAINT ck_indicador_fii_vp CHECK (valor_patrimonial_por_cota > 0),
    CONSTRAINT ck_indicador_fii_vacancia CHECK (
        vacancia_fisica_percentual IS NULL OR vacancia_fisica_percentual BETWEEN 0 AND 100),
    CONSTRAINT ck_indicador_fii_exposicao CHECK (maior_exposicao_percentual BETWEEN 0 AND 100)
);
