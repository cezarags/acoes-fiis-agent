package br.com.acoesfiis.qualidade;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Roda todos os critérios que se aplicam ao ativo e monta o resultado.
 *
 * <p>Não sabe nada de critérios específicos: recebe a lista por injeção (o Spring junta
 * todos os beans {@link CriterioDeQualidade}, na ordem do {@code @Order}). Também não
 * acessa banco: recebe {@link DadosDoAtivo} pronto. Por isso é trivial de testar.
 */
@Component
class AvaliadorDeQualidade {

    private static final Logger log = LoggerFactory.getLogger(AvaliadorDeQualidade.class);

    private final List<CriterioDeQualidade> criterios;

    AvaliadorDeQualidade(List<CriterioDeQualidade> criterios) {
        this.criterios = List.copyOf(criterios);
    }

    ResultadoDaAvaliacao avaliar(DadosDoAtivo dados) {
        List<ResultadoDoCriterio> resultados = criterios.stream()
            .filter(criterio -> criterio.aplicaA(dados.ativo().tipo()))
            .map(criterio -> avaliarComSeguranca(criterio, dados))
            .toList();
        return new ResultadoDaAvaliacao(dados.ativo().id(), dados.ativo().ticker(), dados.ativo().tipo(),
            dados.hoje(), resultados);
    }

    /**
     * Se um critério lançar exceção (um bug, um dado inesperado), o ativo é
     * <b>reprovado</b> naquele critério, e não aprovado por omissão. É fail-closed de
     * novo. O erro vai para o log com stack trace, para não ficar escondido: engolir
     * exceção sem registrar é um dos piores hábitos em código de produção.
     */
    private static ResultadoDoCriterio avaliarComSeguranca(CriterioDeQualidade criterio, DadosDoAtivo dados) {
        try {
            return criterio.avaliar(dados);
        } catch (RuntimeException e) {
            log.error("Erro ao avaliar o critério {} para {}", criterio.codigo(), dados.ativo().ticker(), e);
            return criterio.reprovado("Erro inesperado ao avaliar este critério; por segurança, o ativo foi reprovado.");
        }
    }
}
