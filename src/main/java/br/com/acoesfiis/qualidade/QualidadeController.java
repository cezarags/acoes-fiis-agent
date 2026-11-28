package br.com.acoesfiis.qualidade;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * API do filtro de qualidade.
 *
 * <p>As rotas ficam debaixo de {@code /api/ativos/{ticker}} porque, para quem usa a API,
 * perfil, demonstrativos e qualidade são "coisas do ativo". A separação em módulos é
 * uma decisão interna do código e não precisa vazar para as URLs.
 */
@RestController
class QualidadeController {

    private final FiltroDeQualidade filtro;
    private final DadosDeQualidadeService dados;

    QualidadeController(FiltroDeQualidade filtro, DadosDeQualidadeService dados) {
        this.filtro = filtro;
        this.dados = dados;
    }

    // ---------------------------------------------------------------- avaliação

    @GetMapping("/api/ativos/{ticker}/qualidade")
    ResultadoDaAvaliacao avaliar(@PathVariable String ticker) {
        return filtro.avaliar(ticker);
    }

    @GetMapping("/api/qualidade")
    List<ResultadoDaAvaliacao> avaliarTodos() {
        return filtro.avaliarTodos();
    }

    // ---------------------------------------------------------------- perfil

    @PutMapping("/api/ativos/{ticker}/perfil-de-analise")
    PerfilResposta definirPerfil(@PathVariable String ticker, @Valid @RequestBody NovoPerfil requisicao) {
        return PerfilResposta.de(
            dados.definirPerfil(ticker, requisicao.setor(), requisicao.segmentoDeListagem(), requisicao.tipoFii()));
    }

    // ---------------------------------------------------------------- demonstrativos

    @PostMapping("/api/ativos/{ticker}/demonstrativos")
    ResponseEntity<DemonstrativoResposta> registrarDemonstrativo(@PathVariable String ticker,
                                                                 @Valid @RequestBody NovoDemonstrativo r) {
        DemonstrativoAnual demonstrativo = dados.registrarDemonstrativo(ticker, r.ano(), r.receitaLiquida(),
            r.lucroLiquido(), r.patrimonioLiquido(), r.ebitda(), r.dividaLiquida(), r.indiceBasileia(), r.fonte());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(location).body(DemonstrativoResposta.de(demonstrativo));
    }

    @GetMapping("/api/ativos/{ticker}/demonstrativos")
    List<DemonstrativoResposta> listarDemonstrativos(@PathVariable String ticker) {
        return dados.listarDemonstrativos(ticker).stream().map(DemonstrativoResposta::de).toList();
    }

    // ---------------------------------------------------------------- indicadores de FII

    @PostMapping("/api/ativos/{ticker}/indicadores-fii")
    ResponseEntity<IndicadorFiiResposta> registrarIndicadorFii(@PathVariable String ticker,
                                                               @Valid @RequestBody NovoIndicadorFii r) {
        IndicadorFii indicador = dados.registrarIndicadorFii(ticker, r.dataReferencia(), r.valorPatrimonialPorCota(),
            r.vacanciaFisicaPercentual(), r.maiorExposicaoPercentual(), r.fonte());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(location).body(IndicadorFiiResposta.de(indicador));
    }

    // ---------------------------------------------------------------- DTOs

    /** Ação: setor e segmentoDeListagem. FII: tipoFii. A regra fica em {@link PerfilDeAnalise}. */
    record NovoPerfil(Setor setor, SegmentoDeListagem segmentoDeListagem, TipoFii tipoFii) {
    }

    record PerfilResposta(Setor setor, SegmentoDeListagem segmentoDeListagem, TipoFii tipoFii) {

        static PerfilResposta de(PerfilDeAnalise p) {
            return new PerfilResposta(p.getSetor().orElse(null), p.getSegmentoDeListagem().orElse(null),
                p.getTipoFii().orElse(null));
        }
    }

    record NovoDemonstrativo(
        @Min(1990) @Max(2100) int ano,
        @DecimalMin(value = "0", inclusive = false) @Digits(integer = 18, fraction = 2) BigDecimal receitaLiquida,
        @NotNull @Digits(integer = 18, fraction = 2) BigDecimal lucroLiquido,
        @NotNull @Digits(integer = 18, fraction = 2) BigDecimal patrimonioLiquido,
        @Digits(integer = 18, fraction = 2) BigDecimal ebitda,
        @Digits(integer = 18, fraction = 2) BigDecimal dividaLiquida,
        @DecimalMin("0") @Digits(integer = 3, fraction = 4) BigDecimal indiceBasileia,
        @NotBlank @Size(max = 50) String fonte) {
    }

    /** Devolve também os indicadores calculados, para o usuário conferir a conta. */
    record DemonstrativoResposta(int ano, BigDecimal receitaLiquida, BigDecimal lucroLiquido,
                                 BigDecimal patrimonioLiquido, BigDecimal ebitda, BigDecimal dividaLiquida,
                                 BigDecimal indiceBasileia, BigDecimal roePercentual,
                                 BigDecimal margemLiquidaPercentual, String fonte) {

        static DemonstrativoResposta de(DemonstrativoAnual d) {
            return new DemonstrativoResposta(d.getAno(), d.getReceitaLiquida().orElse(null), d.getLucroLiquido(),
                d.getPatrimonioLiquido(), d.getEbitda().orElse(null), d.getDividaLiquida().orElse(null),
                d.getIndiceBasileia().orElse(null), d.roePercentual().orElse(null),
                d.margemLiquidaPercentual().orElse(null), d.getFonte());
        }
    }

    record NovoIndicadorFii(
        @NotNull LocalDate dataReferencia,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 6)
        BigDecimal valorPatrimonialPorCota,
        @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 4) BigDecimal vacanciaFisicaPercentual,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 4)
        BigDecimal maiorExposicaoPercentual,
        @NotBlank @Size(max = 50) String fonte) {
    }

    record IndicadorFiiResposta(LocalDate dataReferencia, BigDecimal valorPatrimonialPorCota,
                                BigDecimal vacanciaFisicaPercentual, BigDecimal maiorExposicaoPercentual,
                                String fonte) {

        static IndicadorFiiResposta de(IndicadorFii i) {
            return new IndicadorFiiResposta(i.getDataReferencia(), i.getValorPatrimonialPorCota(),
                i.getVacanciaFisicaPercentual().orElse(null), i.getMaiorExposicaoPercentual().orElse(null), i.getFonte());
        }
    }
}
