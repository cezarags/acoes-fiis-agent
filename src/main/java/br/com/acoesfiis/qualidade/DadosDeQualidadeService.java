package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.AtivoResumo;
import br.com.acoesfiis.ativo.AtivoService;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.shared.exception.ConflitoException;
import br.com.acoesfiis.shared.exception.DadoInvalidoException;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro dos dados que alimentam o filtro (perfil, demonstrativos e indicadores de
 * FII). Separado do {@link FiltroDeQualidade} porque são responsabilidades diferentes:
 * um escreve dados, o outro decide. Por enquanto a entrada é manual pela API, sempre
 * com {@code fonte}; quando existir o módulo de coleta, ele chamará estes métodos.
 */
@Service
@Transactional(readOnly = true)
class DadosDeQualidadeService {

    private final AtivoService ativoService;
    private final PerfilDeAnaliseRepository perfilRepository;
    private final DemonstrativoAnualRepository demonstrativoRepository;
    private final IndicadorFiiRepository indicadorFiiRepository;
    private final Clock relogio;

    DadosDeQualidadeService(AtivoService ativoService, PerfilDeAnaliseRepository perfilRepository,
                            DemonstrativoAnualRepository demonstrativoRepository,
                            IndicadorFiiRepository indicadorFiiRepository, Clock relogio) {
        this.ativoService = ativoService;
        this.perfilRepository = perfilRepository;
        this.demonstrativoRepository = demonstrativoRepository;
        this.indicadorFiiRepository = indicadorFiiRepository;
        this.relogio = relogio;
    }

    /** Cria ou substitui o perfil (operação idempotente, por isso é um PUT na API). */
    @Transactional
    PerfilDeAnalise definirPerfil(String ticker, Setor setor, SegmentoDeListagem segmento, TipoFii tipoFii) {
        AtivoResumo ativo = ativoService.buscarPorTicker(ticker);
        PerfilDeAnalise novo = PerfilDeAnalise.para(ativo.id(), ativo.tipo(), setor, segmento, tipoFii);
        return perfilRepository.findById(ativo.id())
            .map(existente -> {
                existente.atualizarCom(novo);
                return existente;
            })
            .orElseGet(() -> perfilRepository.save(novo));
    }

    @Transactional
    DemonstrativoAnual registrarDemonstrativo(String ticker, int ano, BigDecimal receitaLiquida,
                                              BigDecimal lucroLiquido, BigDecimal patrimonioLiquido,
                                              BigDecimal ebitda, BigDecimal dividaLiquida,
                                              BigDecimal indiceBasileia, String fonte) {
        AtivoResumo ativo = exigirTipo(ticker, TipoAtivo.ACAO, "Demonstrativos anuais só se aplicam a ações.");
        if (ano >= LocalDate.now(relogio).getYear()) {
            throw new DadoInvalidoException("O ano %d ainda não terminou.".formatted(ano));
        }
        if (demonstrativoRepository.existsByAtivoIdAndAno(ativo.id(), ano)) {
            throw new ConflitoException("Já existe demonstrativo de %s para %d.".formatted(ativo.ticker(), ano));
        }
        return demonstrativoRepository.save(new DemonstrativoAnual(ativo.id(), ano, receitaLiquida, lucroLiquido,
            patrimonioLiquido, ebitda, dividaLiquida, indiceBasileia, fonte.strip()));
    }

    List<DemonstrativoAnual> listarDemonstrativos(String ticker) {
        return demonstrativoRepository.findByAtivoIdOrderByAnoDesc(ativoService.buscarPorTicker(ticker).id());
    }

    @Transactional
    IndicadorFii registrarIndicadorFii(String ticker, LocalDate dataReferencia, BigDecimal valorPatrimonialPorCota,
                                       BigDecimal vacanciaFisicaPercentual, BigDecimal maiorExposicaoPercentual,
                                       String fonte) {
        AtivoResumo ativo = exigirTipo(ticker, TipoAtivo.FII, "Indicadores de FII só se aplicam a FIIs.");
        if (dataReferencia.isAfter(LocalDate.now(relogio))) {
            throw new DadoInvalidoException("A data de referência não pode estar no futuro.");
        }
        if (indicadorFiiRepository.existsByAtivoIdAndDataReferencia(ativo.id(), dataReferencia)) {
            throw new ConflitoException(
                "Já existem indicadores de %s em %s.".formatted(ativo.ticker(), dataReferencia));
        }
        return indicadorFiiRepository.save(new IndicadorFii(ativo.id(), dataReferencia, valorPatrimonialPorCota,
            vacanciaFisicaPercentual, maiorExposicaoPercentual, fonte.strip()));
    }

    private AtivoResumo exigirTipo(String ticker, TipoAtivo tipo, String mensagem) {
        AtivoResumo ativo = ativoService.buscarPorTicker(ticker);
        if (ativo.tipo() != tipo) {
            throw new RegraDeNegocioException(mensagem);
        }
        return ativo;
    }
}
