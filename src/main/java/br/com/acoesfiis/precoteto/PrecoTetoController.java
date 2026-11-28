package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.AtivoAprovado;
import br.com.acoesfiis.qualidade.FiltroDeQualidade;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API de preço-teto e oportunidades.
 *
 * <p>As consultas de um ativo passam por {@link FiltroDeQualidade#exigirAprovacao}: para
 * um ativo reprovado a resposta é 422 com os motivos da reprovação, nunca um teto.
 *
 * <p>Os dois {@code POST} disparam as rotinas na hora (útil para testar sem esperar o
 * horário do job). São {@code POST} porque gravam dados, e um {@code GET} deve ser
 * seguro para repetir sem efeito colateral.
 */
@RestController
class PrecoTetoController {

    private static final int DIAS_PADRAO_DA_LISTAGEM = 30;

    private final FiltroDeQualidade filtro;
    private final PrecoTetoService precoTetoService;
    private final OportunidadeService oportunidadeService;
    private final RotinasDePrecoTeto rotinas;
    private final Clock relogio;

    PrecoTetoController(FiltroDeQualidade filtro, PrecoTetoService precoTetoService,
                        OportunidadeService oportunidadeService, RotinasDePrecoTeto rotinas, Clock relogio) {
        this.filtro = filtro;
        this.precoTetoService = precoTetoService;
        this.oportunidadeService = oportunidadeService;
        this.rotinas = rotinas;
        this.relogio = relogio;
    }

    // ---------------------------------------------------------------- preço-teto

    /** Calcula agora, com a memória de cálculo de cada método (não grava). */
    @GetMapping("/api/ativos/{ticker}/preco-teto")
    PrecoTetoResposta calcular(@PathVariable String ticker) {
        AtivoAprovado ativo = filtro.exigirAprovacao(ticker);
        return PrecoTetoResposta.de(precoTetoService.calcular(ativo));
    }

    /** Último teto gravado de cada ativo. */
    @GetMapping("/api/precos-teto")
    List<PrecoTetoGravadoResposta> listarGravados() {
        return precoTetoService.maisRecentes().stream().map(PrecoTetoGravadoResposta::de).toList();
    }

    @PostMapping("/api/precos-teto/recalculo")
    ResumoDaRotina recalcular() {
        return rotinas.recalcularPrecosTeto();
    }

    // ---------------------------------------------------------------- oportunidades

    /** Avalia um ativo agora, sem gravar: mostra o veredito mesmo quando não é oportunidade. */
    @GetMapping("/api/ativos/{ticker}/oportunidade")
    AvaliacaoDeOportunidade avaliar(@PathVariable String ticker) {
        return oportunidadeService.avaliar(filtro.exigirAprovacao(ticker));
    }

    @PostMapping("/api/oportunidades/verificacao")
    List<AvaliacaoDeOportunidade> verificar() {
        return rotinas.verificarOportunidades();
    }

    /** Oportunidades registradas desde {@code desde} (padrão: últimos 30 dias). */
    @GetMapping("/api/oportunidades")
    List<OportunidadeResposta> listar(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde) {
        LocalDate inicio = desde != null ? desde : LocalDate.now(relogio).minusDays(DIAS_PADRAO_DA_LISTAGEM);
        return oportunidadeService.listarDesde(inicio).stream().map(OportunidadeResposta::de).toList();
    }

    // ---------------------------------------------------------------- DTOs

    record EstimativaResposta(MetodoDeValuation metodo, boolean calculada, BigDecimal valor, String explicacao) {

        static EstimativaResposta de(Estimativa estimativa) {
            return switch (estimativa) {
                case Estimativa.Calculada(var metodo, var valor, var explicacao) ->
                    new EstimativaResposta(metodo, true, valor, explicacao);
                case Estimativa.NaoCalculada(var metodo, var explicacao) ->
                    new EstimativaResposta(metodo, false, null, explicacao);
            };
        }
    }

    record PrecoTetoResposta(String ticker, TipoAtivo tipo, LocalDate dataCalculo, BigDecimal precoTeto,
                             MetodoDeValuation metodo, List<EstimativaResposta> estimativas) {

        static PrecoTetoResposta de(PrecoTetoCalculado c) {
            return new PrecoTetoResposta(c.ticker(), c.tipo(), c.dataCalculo(),
                c.adotada().map(Estimativa.Calculada::valor).orElse(null),
                c.adotada().map(Estimativa.Calculada::metodo).orElse(null),
                c.estimativas().stream().map(EstimativaResposta::de).toList());
        }
    }

    record PrecoTetoGravadoResposta(Long ativoId, LocalDate dataCalculo, BigDecimal precoTeto,
                                    MetodoDeValuation metodo, BigDecimal tetoBazin, BigDecimal tetoGraham,
                                    BigDecimal tetoPvp, String memoria, Instant calculadoEm) {

        static PrecoTetoGravadoResposta de(PrecoTeto p) {
            return new PrecoTetoGravadoResposta(p.getAtivoId(), p.getDataCalculo(), p.getPrecoTeto().orElse(null),
                p.getMetodo().orElse(null), p.getTetoBazin().orElse(null), p.getTetoGraham().orElse(null),
                p.getTetoPvp().orElse(null), p.getMemoria(), p.getCalculadoEm());
        }
    }

    record OportunidadeResposta(String ticker, LocalDate dataPregao, BigDecimal preco, BigDecimal precoTeto,
                                MetodoDeValuation metodo, BigDecimal margemPercentual, List<String> alertas,
                                Instant registradaEm, Instant atualizadaEm) {

        static OportunidadeResposta de(Oportunidade o) {
            return new OportunidadeResposta(o.getTicker(), o.getDataPregao(), o.getPreco(), o.getPrecoTeto(),
                o.getMetodo(), o.getMargemPercentual(), o.getAlertas(), o.getRegistradaEm(), o.getAtualizadaEm());
        }
    }
}
