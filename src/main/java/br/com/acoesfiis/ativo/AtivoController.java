package br.com.acoesfiis.ativo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * API REST do catálogo de ativos.
 *
 * <p>O controller só traduz HTTP para chamadas de serviço e de volta. Nada de regra de
 * negócio aqui: assim a mesma regra serve para a API, para um job agendado ou para
 * um consumidor de fila no futuro.
 *
 * <p>Os DTOs (records aninhados abaixo) são o contrato público da API. Eles são
 * separados das entidades de propósito: mudar uma coluna no banco não deve mudar o
 * JSON que um cliente recebe, e vice-versa.
 */
@RestController
@RequestMapping("/api/ativos")
class AtivoController {

    private static final int DIAS_PADRAO_DE_COTACOES = 30;

    private final AtivoService ativoService;
    private final MercadoService mercadoService;

    AtivoController(AtivoService ativoService, MercadoService mercadoService) {
        this.ativoService = ativoService;
        this.mercadoService = mercadoService;
    }

    // ---------------------------------------------------------------- ativos

    @PostMapping
    ResponseEntity<AtivoResumo> cadastrar(@Valid @RequestBody NovoAtivo requisicao) {
        AtivoResumo ativo = ativoService.cadastrar(
            requisicao.ticker(), requisicao.nome(), requisicao.tipo(), requisicao.cnpj(),
            requisicao.controleEstatal());
        // 201 Created + cabeçalho Location apontando para o recurso criado (convenção REST).
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{ticker}").buildAndExpand(ativo.ticker()).toUri();
        return ResponseEntity.created(location).body(ativo);
    }

    @GetMapping
    List<AtivoResumo> listar(@RequestParam(required = false) TipoAtivo tipo) {
        return ativoService.listar(tipo);
    }

    @GetMapping("/{ticker}")
    AtivoResumo buscar(@PathVariable String ticker) {
        return ativoService.buscarPorTicker(ticker);
    }

    // ---------------------------------------------------------------- cotações

    @PostMapping("/{ticker}/cotacoes")
    ResponseEntity<CotacaoResposta> registrarCotacao(@PathVariable String ticker,
                                                     @Valid @RequestBody NovaCotacao requisicao) {
        Cotacao cotacao = mercadoService.registrarCotacao(ticker, requisicao.dataPregao(),
            requisicao.abertura(), requisicao.maxima(), requisicao.minima(), requisicao.fechamento(),
            requisicao.volume(), requisicao.fonte());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
            .queryParam("de", cotacao.getDataPregao())
            .queryParam("ate", cotacao.getDataPregao())
            .build().toUri();
        return ResponseEntity.created(location).body(CotacaoResposta.de(cotacao));
    }

    @GetMapping("/{ticker}/cotacoes")
    List<CotacaoResposta> listarCotacoes(
            @PathVariable String ticker,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        LocalDate fim = ate != null ? ate : LocalDate.now();
        LocalDate inicio = de != null ? de : fim.minusDays(DIAS_PADRAO_DE_COTACOES);
        return mercadoService.listarCotacoes(ticker, inicio, fim).stream()
            .map(CotacaoResposta::de)
            .toList();
    }

    // ---------------------------------------------------------------- proventos

    @PostMapping("/{ticker}/proventos")
    ResponseEntity<ProventoResposta> registrarProvento(@PathVariable String ticker,
                                                       @Valid @RequestBody NovoProvento requisicao) {
        Provento provento = mercadoService.registrarProvento(ticker, requisicao.tipo(),
            requisicao.valorPorCota(), requisicao.dataCom(), requisicao.dataPagamento(), requisicao.fonte());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(location).body(ProventoResposta.de(provento));
    }

    @GetMapping("/{ticker}/proventos")
    List<ProventoResposta> listarProventos(@PathVariable String ticker) {
        return mercadoService.listarProventos(ticker).stream()
            .map(ProventoResposta::de)
            .toList();
    }

    // ---------------------------------------------------------------- DTOs

    record NovoAtivo(
        // O formato fino do ticker é validado pelo Value Object Ticker (fonte única da regra).
        @NotBlank String ticker,
        @NotBlank @Size(max = 200) String nome,
        @NotNull TipoAtivo tipo,
        @Pattern(regexp = "\\d{14}", message = "deve ter 14 dígitos, sem pontuação") String cnpj,
        @NotNull ControleEstatal controleEstatal) {
    }

    record NovaCotacao(
        @NotNull LocalDate dataPregao,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 6) BigDecimal abertura,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 6) BigDecimal maxima,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 6) BigDecimal minima,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 6) BigDecimal fechamento,
        @NotNull @PositiveOrZero Long volume,
        @NotBlank @Size(max = 50) String fonte) {
    }

    record CotacaoResposta(LocalDate dataPregao, BigDecimal abertura, BigDecimal maxima, BigDecimal minima,
                           BigDecimal fechamento, long volume, String fonte) {

        static CotacaoResposta de(Cotacao c) {
            return new CotacaoResposta(c.getDataPregao(), c.getAbertura(), c.getMaxima(), c.getMinima(),
                c.getFechamento(), c.getVolume(), c.getFonte());
        }
    }

    record NovoProvento(
        @NotNull TipoProvento tipo,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 8) BigDecimal valorPorCota,
        @NotNull LocalDate dataCom,
        LocalDate dataPagamento,
        @NotBlank @Size(max = 50) String fonte) {
    }

    record ProventoResposta(TipoProvento tipo, BigDecimal valorPorCota, LocalDate dataCom,
                            LocalDate dataPagamento, String fonte) {

        static ProventoResposta de(Provento p) {
            return new ProventoResposta(p.getTipo(), p.getValorPorCota(), p.getDataCom(),
                p.getDataPagamento(), p.getFonte());
        }
    }
}
