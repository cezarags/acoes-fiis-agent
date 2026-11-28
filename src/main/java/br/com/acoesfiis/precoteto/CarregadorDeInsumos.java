package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.CotacaoResumo;
import br.com.acoesfiis.ativo.MercadoService;
import br.com.acoesfiis.ativo.ProventoResumo;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.coleta.LeituraDeMercado;
import br.com.acoesfiis.coleta.LeituraDeMercado.PrecoIntradiario;
import br.com.acoesfiis.qualidade.AtivoAprovado;
import br.com.acoesfiis.qualidade.IndicadoresDeFii;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Busca nos outros módulos os dados que o preço-teto usa. Concentrar as leituras aqui
 * deixa os métodos de cálculo puros e deixa explícito, num único lugar, de quais
 * módulos o preço-teto depende: {@code ativo}, {@code coleta} e {@code qualidade}.
 */
@Component
class CarregadorDeInsumos {

    private static final ZoneId FUSO_DA_B3 = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final MercadoService mercado;
    private final LeituraDeMercado leituraDeMercado;
    private final IndicadoresDeFii indicadoresDeFii;
    private final RegrasDePrecoTeto regras;

    CarregadorDeInsumos(MercadoService mercado, LeituraDeMercado leituraDeMercado, IndicadoresDeFii indicadoresDeFii,
                        RegrasDePrecoTeto regras) {
        this.mercado = mercado;
        this.leituraDeMercado = leituraDeMercado;
        this.indicadoresDeFii = indicadoresDeFii;
        this.regras = regras;
    }

    InsumosDoAtivo insumos(AtivoAprovado ativo, LocalDate hoje) {
        TipoAtivo tipo = ativo.avaliacao().tipo();
        return switch (tipo) {
            case ACAO -> new InsumosDoAtivo(ativo.ativoId(), ativo.ticker(), tipo, proventosDaMedia(ativo, hoje),
                leituraDeMercado.indicadoresPorAcaoMaisRecentes(ativo.ativoId()), Optional.empty(), hoje);
            case FII -> new InsumosDoAtivo(ativo.ativoId(), ativo.ticker(), tipo, List.of(), Optional.empty(),
                indicadoresDeFii.valorPatrimonialMaisRecente(ativo.ativoId()), hoje);
        };
    }

    /**
     * O preço mais recente que temos: o intradiário, se for de um pregão posterior ao
     * último fechamento gravado; senão, o fechamento. Depois das 19h o candle oficial do
     * dia já chegou e passa a valer.
     */
    Optional<CotacaoAtual> cotacaoAtual(AtivoAprovado ativo) {
        Optional<CotacaoResumo> fechamento = mercado.ultimaCotacao(ativo.ticker());
        Optional<PrecoIntradiario> intradiario = leituraDeMercado.ultimoPrecoIntradiario(ativo.ativoId());

        if (intradiario.isPresent()) {
            PrecoIntradiario p = intradiario.get();
            LocalDate pregao = p.momento().atZone(FUSO_DA_B3).toLocalDate();
            boolean maisNovoQueOFechamento = fechamento.map(f -> pregao.isAfter(f.dataPregao())).orElse(true);
            if (maisNovoQueOFechamento) {
                String origem = "intradiário %s às %s".formatted(p.fonte(), HORA.format(p.momento().atZone(FUSO_DA_B3)));
                return Optional.of(new CotacaoAtual(p.preco(), pregao, origem));
            }
        }
        return fechamento.map(f -> new CotacaoAtual(f.fechamento(), f.dataPregao(), "fechamento de " + f.dataPregao()));
    }

    /** Só os anos que entram na média do Bazin, e não o histórico inteiro. */
    private List<ProventoResumo> proventosDaMedia(AtivoAprovado ativo, LocalDate hoje) {
        int primeiroAno = hoje.getYear() - regras.acoes().anosNaMediaDeDividendos();
        return mercado.proventosDesde(ativo.ticker(), LocalDate.of(primeiroAno, 1, 1));
    }
}
