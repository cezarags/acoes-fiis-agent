package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.qualidade.AtivoAprovado;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso do preço-teto. Todos recebem {@link AtivoAprovado}: não existe teto de
 * ativo reprovado neste sistema. Um ativo reprovado não é "barato", é "fora do radar".
 */
@Service
@Transactional(readOnly = true)
class PrecoTetoService {

    private final CarregadorDeInsumos carregador;
    private final CalculadoraDePrecoTeto calculadora;
    private final PrecoTetoRepository repository;
    private final Clock relogio;

    PrecoTetoService(CarregadorDeInsumos carregador, CalculadoraDePrecoTeto calculadora,
                     PrecoTetoRepository repository, Clock relogio) {
        this.carregador = carregador;
        this.calculadora = calculadora;
        this.repository = repository;
        this.relogio = relogio;
    }

    /** Calcula agora, sem gravar (para o usuário consultar). */
    PrecoTetoCalculado calcular(AtivoAprovado ativo) {
        return calculadora.calcular(carregador.insumos(ativo, LocalDate.now(relogio)));
    }

    /** Calcula e grava a fotografia do dia; rodar de novo no mesmo dia substitui. */
    @Transactional
    PrecoTetoCalculado calcularEGravar(AtivoAprovado ativo) {
        PrecoTetoCalculado calculo = calcular(ativo);
        repository.findByAtivoIdAndDataCalculo(calculo.ativoId(), calculo.dataCalculo())
            .ifPresentOrElse(
                existente -> existente.atualizarCom(calculo, relogio.instant()),
                () -> repository.save(new PrecoTeto(calculo, relogio.instant())));
        return calculo;
    }

    Optional<TetoVigente> vigente(AtivoAprovado ativo) {
        return repository.findFirstByAtivoIdOrderByDataCalculoDesc(ativo.ativoId()).flatMap(PrecoTeto::vigente);
    }

    List<PrecoTeto> maisRecentes() {
        return repository.findMaisRecentesDeCadaAtivo();
    }
}
