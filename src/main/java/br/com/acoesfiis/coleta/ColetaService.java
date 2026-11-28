package br.com.acoesfiis.coleta;

import br.com.acoesfiis.ativo.AtivoResumo;
import br.com.acoesfiis.ativo.AtivoService;
import br.com.acoesfiis.ativo.ImportacaoDeMercadoService;
import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.coleta.provedor.AcessoRecusadoException;
import br.com.acoesfiis.coleta.provedor.CandleDiario;
import br.com.acoesfiis.coleta.provedor.CotacaoDeCambio;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.DemonstrativoColetado;
import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.IndicadoresDeFiiColetados;
import br.com.acoesfiis.coleta.provedor.LimiteDeRequisicoesException;
import br.com.acoesfiis.coleta.provedor.ProvedorDeDadosDeMercado;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import br.com.acoesfiis.coleta.provedor.ValorMacroeconomico;
import br.com.acoesfiis.qualidade.ImportacaoDeQualidadeService;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Orquestra a coleta: pergunta à fonte, em lotes, e grava o resultado.
 *
 * <p>Quatro decisões de projeto importantes:
 * <ol>
 *   <li><b>Lotes.</b> Cada chamada à fonte leva até {@link ProvedorDeDadosDeMercado#ativosPorRequisicao()}
 *       tickers. No plano Startup da brapi, 30 ativos viram 3 requisições em vez de 30.</li>
 *   <li><b>Isolamento de falhas por lote.</b> Se a fonte falhar no lote de PETR4, seguimos
 *       para o próximo. E se um ativo do lote tiver um dado inválido, só ele é descartado.
 *       Um job "tudo ou nada" perderia os dados de 30 ativos por causa de um.</li>
 *   <li><b>Sem transação em volta do laço.</b> Cada gravação é sua própria transação. Uma
 *       transação longa seguraria uma conexão do banco durante minutos de chamadas HTTP,
 *       e um erro no último ativo desfaria os anteriores.</li>
 *   <li><b>Idempotência.</b> Rodar o mesmo job duas vezes não duplica nada. Isso deixa
 *       seguro reexecutar depois de uma falha, sem pensar.</li>
 * </ol>
 */
@Service
class ColetaService {

    private static final Logger log = LoggerFactory.getLogger(ColetaService.class);

    /** Pedimos uma semana de candles para recuperar pregões perdidos (servidor fora do ar...). */
    static final int DIAS_DE_HISTORICO = 7;
    /** Proventos anunciados no último ano; os já salvos são reconhecidos e ignorados. */
    static final int DIAS_DE_PROVENTOS = 365;

    private final ProvedorDeDadosDeMercado provedor;
    private final AtivoService ativoService;
    private final ImportacaoDeMercadoService importacao;
    private final ImportacaoDeQualidadeService importacaoDeQualidade;
    private final CotacaoIntradiariaRepository cotacoesIntradiarias;
    private final IndicadorFundamentalistaRepository indicadores;
    private final CotacaoCambioRepository cambio;
    private final IndicadorMacroRepository macro;
    private final CalendarioDoPregao calendario;
    private final ColetaProperties propriedades;
    private final Clock relogio;

    ColetaService(ProvedorDeDadosDeMercado provedor, AtivoService ativoService,
                  ImportacaoDeMercadoService importacao, ImportacaoDeQualidadeService importacaoDeQualidade,
                  CotacaoIntradiariaRepository cotacoesIntradiarias, IndicadorFundamentalistaRepository indicadores,
                  CotacaoCambioRepository cambio, IndicadorMacroRepository macro, CalendarioDoPregao calendario,
                  ColetaProperties propriedades, Clock relogio) {
        this.provedor = provedor;
        this.ativoService = ativoService;
        this.importacao = importacao;
        this.importacaoDeQualidade = importacaoDeQualidade;
        this.cotacoesIntradiarias = cotacoesIntradiarias;
        this.indicadores = indicadores;
        this.cambio = cambio;
        this.macro = macro;
        this.calendario = calendario;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    /** A cada 15 minutos: último preço de cada ativo (ações e FIIs), só durante o pregão. */
    ResumoDaColeta coletarCotacoesIntradiarias() {
        String job = "cotações intradiárias";
        if (!calendario.emPregao(ZonedDateTime.now(relogio))) {
            return ResumoDaColeta.pulado(job, "fora do horário de pregão");
        }
        return emLotes(job, ativoService.listar(null), provedor::cotacoesAtuais,
            (AtivoResumo ativo, CotacaoInstantanea c, Contador contador) -> {
                // Com atraso de 30 min e coleta a cada 15, metade das leituras repete a anterior.
                if (cotacoesIntradiarias.existsByAtivoIdAndMomentoCotacaoAndFonte(ativo.id(), c.momento(),
                    provedor.nome())) {
                    contador.repetido();
                    return;
                }
                cotacoesIntradiarias.save(
                    new CotacaoIntradiaria(ativo.id(), c.preco(), c.momento(), relogio.instant(), provedor.nome()));
                contador.gravado();
            });
    }

    /** Depois do fechamento: candles diários dos últimos dias. */
    ResumoDaColeta coletarFechamentos() {
        return emLotes("fechamentos diários", ativoService.listar(null),
            lote -> provedor.historicoRecente(lote, DIAS_DE_HISTORICO),
            (AtivoResumo ativo, List<CandleDiario> candles, Contador contador) -> {
                for (CandleDiario candle : candles) {
                    try {
                        contador.registrar(importacao.importarCotacaoDiaria(ativo.ticker(), candle.dataPregao(),
                            candle.abertura(), candle.maxima(), candle.minima(), candle.fechamento(),
                            candle.volume(), provedor.nome()));
                    } catch (RegraDeNegocioException e) {
                        log.warn("Candle de {} em {} rejeitado: {}", ativo.ticker(), candle.dataPregao(), e.getMessage());
                        contador.rejeitado();
                    }
                }
            });
    }

    /**
     * Uma vez por dia: proventos anunciados. Ações e FIIs vão em chamadas separadas porque
     * a fonte tem uma rota para cada. Alimenta o preço-teto de Bazin e o critério de
     * dividendos constantes do filtro de qualidade.
     */
    ResumoDaColeta coletarProventos() {
        LocalDate desde = LocalDate.now(relogio).minusDays(DIAS_DE_PROVENTOS);
        Gravacao<List<ProventoColetado>> gravar = (ativo, proventos, contador) -> {
            for (ProventoColetado p : proventos) {
                contador.registrar(importacao.importarProvento(ativo.ticker(), p.tipo(), p.valorPorCota(),
                    p.dataCom(), p.dataPagamento(), provedor.nome()));
            }
        };
        ResumoDaColeta acoes = emLotes("proventos de ações", ativoService.listar(TipoAtivo.ACAO),
            lote -> provedor.proventos(lote, TipoAtivo.ACAO, desde), gravar);
        if (acoes.interrompido()) {
            // 401/403/cota esgotada valem para a conta inteira: não insistimos nos FIIs.
            return acoes;
        }
        ResumoDaColeta fiis = emLotes("proventos de FIIs", ativoService.listar(TipoAtivo.FII),
            lote -> provedor.proventos(lote, TipoAtivo.FII, desde), gravar);
        return acoes.somar("proventos", fiis);
    }

    /** Uma vez por semana: indicadores fundamentalistas das ações (FIIs têm outros indicadores). */
    ResumoDaColeta coletarIndicadores() {
        LocalDate hoje = LocalDate.now(relogio);
        // Quem já tem registro do dia nem é consultado: economiza cota.
        List<AtivoResumo> pendentes = ativoService.listar(TipoAtivo.ACAO).stream()
            .filter(a -> !indicadores.existsByAtivoIdAndDataReferenciaAndFonte(a.id(), hoje, provedor.nome()))
            .toList();
        ResumoDaColeta resumo = emLotes("indicadores", pendentes, provedor::indicadores,
            (AtivoResumo ativo, IndicadoresColetados valores, Contador contador) -> {
                indicadores.save(new IndicadorFundamentalista(ativo.id(), hoje, valores, provedor.nome()));
                contador.gravado();
            });
        int jaColetados = ativoService.listar(TipoAtivo.ACAO).size() - pendentes.size();
        return resumo.comRepetidos(jaColetados);
    }

    /**
     * Uma vez por semana: DRE e balanço anuais das ações, gravados em
     * {@code demonstrativo_anual}, que é o que o filtro de qualidade lê (ROE, lucro,
     * margem, dívida). Antes, esses dados só entravam à mão.
     */
    ResumoDaColeta coletarDemonstrativos() {
        return emLotes("demonstrativos anuais", ativoService.listar(TipoAtivo.ACAO), provedor::demonstrativosAnuais,
            (AtivoResumo ativo, List<DemonstrativoColetado> anos, Contador contador) -> {
                for (DemonstrativoColetado d : anos) {
                    try {
                        contador.registrar(importacaoDeQualidade.importarDemonstrativo(ativo.ticker(), d.ano(),
                            d.receitaLiquida(), d.lucroLiquido(), d.patrimonioLiquido(), d.ebitda(),
                            d.dividaLiquida(), provedor.nome()));
                    } catch (RegraDeNegocioException e) {
                        log.warn("Demonstrativo {} de {} rejeitado: {}", d.ano(), ativo.ticker(), e.getMessage());
                        contador.rejeitado();
                    }
                }
            });
    }

    /**
     * Uma vez por semana: VP por cota dos FIIs (informe mensal à CVM), gravado em
     * {@code indicador_fii}. Alimenta o critério de P/VP do filtro de qualidade e o
     * preço-teto por P/VP.
     */
    ResumoDaColeta coletarIndicadoresDeFii() {
        return emLotes("indicadores de FIIs", ativoService.listar(TipoAtivo.FII), provedor::indicadoresDeFii,
            (AtivoResumo ativo, IndicadoresDeFiiColetados i, Contador contador) -> contador.registrar(
                importacaoDeQualidade.importarIndicadorFii(ativo.ticker(), i.dataReferencia(),
                    i.valorPatrimonialPorCota(), provedor.nome())));
    }

    /** Dias úteis: cotação dos pares de moedas configurados. */
    ResumoDaColeta coletarCambio() {
        List<String> pares = propriedades.paresDeMoedas();
        return chamadaUnica("câmbio", pares.size(), contador -> {
            for (CotacaoDeCambio c : provedor.cambio(pares)) {
                if (cambio.existsByParAndMomentoCotacaoAndFonte(c.par(), c.momento(), provedor.nome())) {
                    contador.repetido();
                    continue;
                }
                cambio.save(new CotacaoCambio(c.par(), c.compra(), c.venda(), c.momento(), relogio.instant(),
                    provedor.nome()));
                contador.gravado();
            }
        });
    }

    /** Uma vez por dia: último valor das séries macro configuradas (Selic, CDI, IPCA...). */
    ResumoDaColeta coletarIndicadoresMacro() {
        List<String> series = propriedades.seriesMacro();
        return chamadaUnica("indicadores macro", series.size(), contador -> {
            for (ValorMacroeconomico v : provedor.indicadoresMacro(series)) {
                if (macro.existsBySerieAndDataReferenciaAndFonte(v.serie(), v.data(), provedor.nome())) {
                    contador.repetido();
                    continue;
                }
                macro.save(new IndicadorMacro(v.serie(), v.data(), v.valor(), v.unidade(), provedor.nome()));
                contador.gravado();
            }
        });
    }

    // ======================================================== laço comum

    /** O que fazer com o dado de um ativo que a fonte devolveu. */
    @FunctionalInterface
    private interface Gravacao<T> {
        void gravar(AtivoResumo ativo, T dado, Contador contador);
    }

    /**
     * O laço que todos os jobs por ativo compartilham. Concentrar aqui o tratamento de
     * erro evita repetir o mesmo try/catch seis vezes (e esquecer um detalhe em uma delas).
     *
     * <p>Erros e o que fazemos com cada um:
     * <ul>
     *   <li>{@link AcessoRecusadoException} (401/403): vale para a conta inteira.
     *       Interrompe o job; os próximos lotes ouviriam o mesmo "não".</li>
     *   <li>{@link LimiteDeRequisicoesException} que sobrou das retentativas (429): a cota
     *       acabou ou a fonte pediu uma pausa longa. Interrompe também.</li>
     *   <li>outra {@link FalhaNoProvedorException}: perde o lote, segue para o próximo.</li>
     *   <li>erro ao gravar um ativo: perde só aquele ativo.</li>
     * </ul>
     */
    private <T> ResumoDaColeta emLotes(String job, List<AtivoResumo> ativos,
                                       Function<List<Ticker>, Map<Ticker, T>> consulta, Gravacao<T> gravacao) {
        Contador contador = new Contador();
        String interrupcao = null;
        int tamanho = Math.max(1, provedor.ativosPorRequisicao());
        for (int inicio = 0; inicio < ativos.size() && interrupcao == null; inicio += tamanho) {
            List<AtivoResumo> lote = ativos.subList(inicio, Math.min(inicio + tamanho, ativos.size()));
            List<Ticker> tickers = lote.stream().map(a -> new Ticker(a.ticker())).toList();
            Map<Ticker, T> dados;
            try {
                dados = consulta.apply(tickers);
            } catch (AcessoRecusadoException | LimiteDeRequisicoesException e) {
                interrupcao = e.getMessage();
                log.warn("Job '{}' interrompido no lote {}: {}", job, tickers, e.getMessage());
                continue;
            } catch (FalhaNoProvedorException e) {
                contador.falhas += lote.size();
                log.error("Job '{}': falha ao coletar o lote {}: {}", job, tickers, e.getMessage());
                continue;
            } catch (RuntimeException e) {
                // Bug nosso ou dado muito fora do esperado. Registramos com stack trace e
                // seguimos: um lote problemático não pode impedir a coleta dos outros.
                contador.falhas += lote.size();
                log.error("Job '{}': erro inesperado ao coletar o lote {}", job, tickers, e);
                continue;
            }
            for (AtivoResumo ativo : lote) {
                T dado = dados.get(new Ticker(ativo.ticker()));
                if (dado == null) {
                    continue; // a fonte não tem esse dado para esse ativo: normal
                }
                try {
                    gravacao.gravar(ativo, dado, contador);
                } catch (RuntimeException e) {
                    contador.falha();
                    log.error("Job '{}': erro ao gravar {}", job, ativo.ticker(), e);
                }
            }
        }
        return concluir(job, ativos.size(), contador, interrupcao);
    }

    /** Para jobs que não são por ativo (câmbio, macro): uma chamada, mesmo tratamento de erro. */
    private ResumoDaColeta chamadaUnica(String job, int itens, java.util.function.Consumer<Contador> tarefa) {
        Contador contador = new Contador();
        String interrupcao = null;
        if (itens > 0) {
            try {
                tarefa.accept(contador);
            } catch (AcessoRecusadoException | LimiteDeRequisicoesException e) {
                interrupcao = e.getMessage();
                log.warn("Job '{}' interrompido: {}", job, e.getMessage());
            } catch (RuntimeException e) {
                contador.falha();
                log.error("Job '{}': falha na coleta", job, e);
            }
        }
        return concluir(job, itens, contador, interrupcao);
    }

    private ResumoDaColeta concluir(String job, int itens, Contador contador, String interrupcao) {
        ResumoDaColeta resumo = new ResumoDaColeta(job, itens, contador.gravados, contador.repetidos,
            contador.rejeitados, contador.falhas, interrupcao);
        log.info("Coleta '{}' via {}: {}", job, provedor.nome(), resumo);
        return resumo;
    }

    /** Acumulador mutável, local a uma execução (não é compartilhado entre threads). */
    private static final class Contador {
        private int gravados;
        private int repetidos;
        private int rejeitados;
        private int falhas;

        void gravado() {
            gravados++;
        }

        void repetido() {
            repetidos++;
        }

        void registrar(boolean novo) {
            if (novo) {
                gravado();
            } else {
                repetido();
            }
        }

        void rejeitado() {
            rejeitados++;
        }

        void falha() {
            falhas++;
        }
    }
}
