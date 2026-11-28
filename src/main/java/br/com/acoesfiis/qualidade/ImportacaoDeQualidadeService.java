package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.AtivoResumo;
import br.com.acoesfiis.ativo.AtivoService;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Porta de entrada pública do módulo {@code qualidade} para dados que chegam de fontes
 * automáticas (o módulo {@code coleta}). Mesmo raciocínio do
 * {@link br.com.acoesfiis.ativo.ImportacaoDeMercadoService}:
 * <ul>
 *   <li>na API manual ({@link DadosDeQualidadeService}), cadastrar de novo o mesmo ano é
 *       um erro do usuário (HTTP 409);</li>
 *   <li>na coleta, receber de novo o mesmo ano é o normal (a fonte devolve os últimos
 *       anos toda semana). Aqui a operação é <b>idempotente</b> e devolve {@code false}.</li>
 * </ul>
 *
 * <p>O que já existe <b>não é sobrescrito</b>. Um demonstrativo cadastrado à mão (talvez
 * conferido no site de RI da empresa) vale mais que o da coleta. Se a empresa republicar
 * um balanço, a correção é manual e consciente.
 */
@Service
public class ImportacaoDeQualidadeService {

    private final AtivoService ativoService;
    private final DemonstrativoAnualRepository demonstrativos;
    private final IndicadorFiiRepository indicadoresFii;
    private final Clock relogio;

    ImportacaoDeQualidadeService(AtivoService ativoService, DemonstrativoAnualRepository demonstrativos,
                                 IndicadorFiiRepository indicadoresFii, Clock relogio) {
        this.ativoService = ativoService;
        this.demonstrativos = demonstrativos;
        this.indicadoresFii = indicadoresFii;
        this.relogio = relogio;
    }

    /**
     * Grava o demonstrativo do ano se ainda não houver um. Ano corrente é ignorado: o
     * exercício não terminou, e o filtro só trabalha com anos fechados.
     *
     * @throws RegraDeNegocioException se o ativo não for ação ou o dado violar as regras
     */
    @Transactional
    public boolean importarDemonstrativo(String ticker, int ano, BigDecimal receitaLiquida, BigDecimal lucroLiquido,
                                         BigDecimal patrimonioLiquido, BigDecimal ebitda, BigDecimal dividaLiquida,
                                         String fonte) {
        AtivoResumo ativo = exigirTipo(ticker, TipoAtivo.ACAO);
        if (ano >= LocalDate.now(relogio).getYear() || demonstrativos.existsByAtivoIdAndAno(ativo.id(), ano)) {
            return false;
        }
        // Índice de Basileia (só bancos) não vem da coleta: fica nulo.
        demonstrativos.save(new DemonstrativoAnual(ativo.id(), ano, receitaLiquida, lucroLiquido, patrimonioLiquido,
            ebitda, dividaLiquida, null, fonte));
        return true;
    }

    /**
     * Grava os indicadores do FII na data de referência se ainda não houver registro
     * nessa data. Vacância e concentração ficam nulas: a fonte automática não as informa.
     */
    @Transactional
    public boolean importarIndicadorFii(String ticker, LocalDate dataReferencia, BigDecimal valorPatrimonialPorCota,
                                        String fonte) {
        AtivoResumo ativo = exigirTipo(ticker, TipoAtivo.FII);
        if (dataReferencia.isAfter(LocalDate.now(relogio))
            || indicadoresFii.existsByAtivoIdAndDataReferencia(ativo.id(), dataReferencia)) {
            return false;
        }
        indicadoresFii.save(new IndicadorFii(ativo.id(), dataReferencia, valorPatrimonialPorCota, null, null, fonte));
        return true;
    }

    private AtivoResumo exigirTipo(String ticker, TipoAtivo tipo) {
        AtivoResumo ativo = ativoService.buscarPorTicker(ticker);
        if (ativo.tipo() != tipo) {
            throw new RegraDeNegocioException("%s não é %s.".formatted(ticker, tipo));
        }
        return ativo;
    }
}
