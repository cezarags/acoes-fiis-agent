package br.com.acoesfiis.coleta;

import br.com.acoesfiis.ativo.AtivoResumo;
import br.com.acoesfiis.ativo.AtivoService;
import br.com.acoesfiis.ativo.ImportacaoDeMercadoService;
import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.coleta.provedor.AcessoRecusadoException;
import br.com.acoesfiis.coleta.provedor.CandleDiario;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.ProvedorDeDadosDeMercado;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Orquestra a coleta: para cada ativo cadastrado, pergunta à fonte e grava o resultado.
 *
 * <p>Três decisões de projeto importantes:
 * <ol>
 *   <li><b>Isolamento de falhas por ativo.</b> Se a fonte falhar para PETR4, seguimos para
 *       VALE3. Um job "tudo ou nada" perderia os dados de 30 ativos por causa de um.</li>
 *   <li><b>Sem transação em volta do laço.</b> Cada gravação é sua própria transação (está
 *       no {@link ImportacaoDeMercadoService} ou no {@code save} do repositório). Uma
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
    private final CotacaoIntradiariaRepository cotacoesIntradiarias;
    private final IndicadorFundamentalistaRepository indicadores;
    private final CalendarioDoPregao calendario;
    private final Clock relogio;

    ColetaService(ProvedorDeDadosDeMercado provedor, AtivoService ativoService,
                  ImportacaoDeMercadoService importacao, CotacaoIntradiariaRepository cotacoesIntradiarias,
                  IndicadorFundamentalistaRepository indicadores, CalendarioDoPregao calendario, Clock relogio) {
        this.provedor = provedor;
        this.ativoService = ativoService;
        this.importacao = importacao;
        this.cotacoesIntradiarias = cotacoesIntradiarias;
        this.indicadores = indicadores;
        this.calendario = calendario;
        this.relogio = relogio;
    }

    /** A cada 15 minutos: último preço de cada ativo, só durante o pregão. */
    ResumoDaColeta coletarCotacoesIntradiarias() {
        String job = "cotações intradiárias";
        if (!calendario.emPregao(ZonedDateTime.now(relogio))) {
            return ResumoDaColeta.pulado(job, "fora do horário de pregão");
        }
        return paraCadaAtivo(job, ativoService.listar(null), (ativo, contador) -> {
            Optional<CotacaoInstantanea> cotacao = provedor.cotacaoAtual(new Ticker(ativo.ticker()));
            if (cotacao.isEmpty()) {
                return;
            }
            CotacaoInstantanea c = cotacao.get();
            // Com atraso de 30 min e coleta a cada 15, metade das leituras repete a anterior.
            if (cotacoesIntradiarias.existsByAtivoIdAndMomentoCotacaoAndFonte(ativo.id(), c.momento(), provedor.nome())) {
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
        String job = "fechamentos diários";
        return paraCadaAtivo(job, ativoService.listar(null), (ativo, contador) -> {
            List<CandleDiario> candles = provedor.historicoRecente(new Ticker(ativo.ticker()), DIAS_DE_HISTORICO);
            for (CandleDiario candle : candles) {
                try {
                    boolean novo = importacao.importarCotacaoDiaria(ativo.ticker(), candle.dataPregao(),
                        candle.abertura(), candle.maxima(), candle.minima(), candle.fechamento(),
                        candle.volume(), provedor.nome());
                    contador.registrar(novo);
                } catch (RegraDeNegocioException e) {
                    log.warn("Candle de {} em {} rejeitado: {}", ativo.ticker(), candle.dataPregao(), e.getMessage());
                    contador.rejeitado();
                }
            }
        });
    }

    /** Uma vez por dia: proventos anunciados. */
    ResumoDaColeta coletarProventos() {
        String job = "proventos";
        LocalDate desde = LocalDate.now(relogio).minusDays(DIAS_DE_PROVENTOS);
        return paraCadaAtivo(job, ativoService.listar(null), (ativo, contador) -> {
            List<ProventoColetado> proventos =
                provedor.proventos(new Ticker(ativo.ticker()), ativo.tipo(), desde);
            for (ProventoColetado p : proventos) {
                contador.registrar(importacao.importarProvento(ativo.ticker(), p.tipo(), p.valorPorCota(),
                    p.dataCom(), p.dataPagamento(), provedor.nome()));
            }
        });
    }

    /** Uma vez por semana: indicadores fundamentalistas das ações (FIIs têm outros indicadores). */
    ResumoDaColeta coletarIndicadores() {
        String job = "indicadores";
        LocalDate hoje = LocalDate.now(relogio);
        return paraCadaAtivo(job, ativoService.listar(TipoAtivo.ACAO), (ativo, contador) -> {
            if (indicadores.existsByAtivoIdAndDataReferenciaAndFonte(ativo.id(), hoje, provedor.nome())) {
                contador.repetido();
                return;
            }
            Optional<IndicadoresColetados> valores = provedor.indicadores(new Ticker(ativo.ticker()));
            if (valores.isPresent()) {
                indicadores.save(new IndicadorFundamentalista(ativo.id(), hoje, valores.get(), provedor.nome()));
                contador.gravado();
            }
        });
    }

    // ======================================================== laço comum

    @FunctionalInterface
    private interface TarefaPorAtivo {
        void executar(AtivoResumo ativo, Contador contador);
    }

    /**
     * O laço que todos os jobs compartilham. Concentrar aqui o tratamento de erro evita
     * repetir o mesmo try/catch quatro vezes (e esquecer um detalhe em uma delas).
     */
    private ResumoDaColeta paraCadaAtivo(String job, List<AtivoResumo> ativos, TarefaPorAtivo tarefa) {
        Contador contador = new Contador();
        String interrupcao = null;
        for (AtivoResumo ativo : ativos) {
            try {
                tarefa.executar(ativo, contador);
            } catch (AcessoRecusadoException e) {
                interrupcao = e.getMessage();
                log.warn("Job '{}' interrompido em {}: {}", job, ativo.ticker(), e.getMessage());
                break;
            } catch (FalhaNoProvedorException e) {
                contador.falha();
                log.error("Job '{}': falha ao coletar {}: {}", job, ativo.ticker(), e.getMessage());
            } catch (RuntimeException e) {
                // Bug nosso ou dado muito fora do esperado. Registramos com stack trace e
                // seguimos: um ativo problemático não pode impedir a coleta dos outros.
                contador.falha();
                log.error("Job '{}': erro inesperado ao coletar {}", job, ativo.ticker(), e);
            }
        }
        ResumoDaColeta resumo = new ResumoDaColeta(job, ativos.size(), contador.gravados, contador.repetidos,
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
