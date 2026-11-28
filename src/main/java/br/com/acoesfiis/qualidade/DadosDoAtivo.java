package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.AtivoResumo;
import br.com.acoesfiis.ativo.CotacaoResumo;
import br.com.acoesfiis.ativo.ProventoResumo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Tudo o que os critérios precisam saber sobre um ativo, já carregado.
 *
 * <p>Os critérios recebem este objeto e <b>não acessam banco nem relógio</b>. Isso os
 * torna funções puras: mesma entrada, mesma saída. Testar um critério é só montar um
 * {@code DadosDoAtivo} em memória, sem Spring e sem banco, em milissegundos.
 *
 * <p>Também evita o problema N+1 escondido: se cada um dos 12 critérios buscasse seus
 * dados, seriam até 12 consultas por ativo. Aqui o serviço carrega tudo uma vez.
 *
 * @param demonstrativos em qualquer ordem; os métodos abaixo ordenam
 * @param indicadoresFii os relatórios mais recentes do FII, em qualquer ordem. Mais de um
 *                       porque cada fonte traz campos diferentes: a coleta automática traz
 *                       o VP por cota todo mês, mas vacância e concentração podem vir de um
 *                       relatório gerencial cadastrado à mão em outra data.
 * @param hoje           data da avaliação, vinda do {@link java.time.Clock}
 */
record DadosDoAtivo(AtivoResumo ativo, Optional<PerfilDeAnalise> perfil, List<DemonstrativoAnual> demonstrativos,
                    List<IndicadorFii> indicadoresFii, List<ProventoResumo> proventos,
                    Optional<CotacaoResumo> ultimaCotacao, LocalDate hoje) {

    static final String SEM_PERFIL = "Perfil de análise não cadastrado (setor e segmento para ações, "
        + "tipo para FIIs). Sem ele não sabemos quais regras se aplicam.";

    DadosDoAtivo {
        Objects.requireNonNull(ativo, "ativo");
        Objects.requireNonNull(perfil, "perfil");
        Objects.requireNonNull(ultimaCotacao, "ultimaCotacao");
        Objects.requireNonNull(hoje, "hoje");
        demonstrativos = demonstrativos.stream()
            .sorted(Comparator.comparingInt(DemonstrativoAnual::getAno).reversed())
            .toList();
        indicadoresFii = indicadoresFii.stream()
            .sorted(Comparator.comparing(IndicadorFii::getDataReferencia).reversed())
            .toList();
        proventos = List.copyOf(proventos);
    }

    /**
     * Os anos <b>consecutivos</b> mais recentes de demonstrativos, do mais novo ao mais
     * antigo. Indisponível se os dados estiverem velhos ou forem poucos.
     *
     * <p>Por que consecutivos? Um buraco no histórico pode esconder justamente o ano de
     * prejuízo. Se falta 2022, não dizemos "5 anos de lucro"; dizemos que faltam dados.
     */
    Disponibilidade<List<DemonstrativoAnual>> historicoAnual(RegrasDeQualidade.Historico regras) {
        return switch (demonstrativoMaisRecente(regras)) {
            case Indisponivel<DemonstrativoAnual>(var motivo) -> new Indisponivel<>(motivo);
            case Disponivel<DemonstrativoAnual>(var maisRecente) -> {
                List<DemonstrativoAnual> consecutivos = new ArrayList<>();
                int anoEsperado = maisRecente.getAno();
                for (DemonstrativoAnual demonstrativo : demonstrativos) {
                    if (demonstrativo.getAno() != anoEsperado || consecutivos.size() == regras.anosMaximos()) {
                        break;
                    }
                    consecutivos.add(demonstrativo);
                    anoEsperado--;
                }
                if (consecutivos.size() < regras.anosMinimos()) {
                    int maisAntigo = consecutivos.getLast().getAno();
                    yield new Indisponivel<>(("Há %d ano(s) consecutivo(s) de demonstrativos (%d a %d); "
                        + "o mínimo é %d.").formatted(consecutivos.size(), maisAntigo, maisRecente.getAno(),
                        regras.anosMinimos()));
                }
                yield new Disponivel<>(List.copyOf(consecutivos));
            }
        };
    }

    /** O demonstrativo do ano mais recente, se não estiver desatualizado. */
    Disponibilidade<DemonstrativoAnual> demonstrativoMaisRecente(RegrasDeQualidade.Historico regras) {
        if (demonstrativos.isEmpty()) {
            return new Indisponivel<>("Nenhum demonstrativo anual cadastrado.");
        }
        DemonstrativoAnual maisRecente = demonstrativos.getFirst();
        int ultimoAnoFechado = hoje.getYear() - 1;
        int anoMinimoAceito = ultimoAnoFechado - regras.defasagemMaximaEmAnos();
        if (maisRecente.getAno() < anoMinimoAceito) {
            return new Indisponivel<>("O demonstrativo mais recente é de %d; precisamos de %d ou mais novo."
                .formatted(maisRecente.getAno(), anoMinimoAceito));
        }
        return new Disponivel<>(maisRecente);
    }

    /** O indicador de FII mais recente, se tiver no máximo {@code idadeMaximaEmDias}. */
    Disponibilidade<IndicadorFii> indicadorFiiRecente(int idadeMaximaEmDias) {
        return indicadorFiiRecenteCom(idadeMaximaEmDias, indicador -> true, "indicador do FII (relatório gerencial)");
    }

    /**
     * O indicador de FII mais recente que tenha o dado que o critério precisa
     * ({@code temODado}), se tiver no máximo {@code idadeMaximaEmDias}.
     *
     * <p>Exemplo: o relatório de outubro (coleta automática) tem VP, mas não tem
     * concentração; o de setembro (cadastrado à mão) tem. O critério de concentração usa
     * o de setembro, e a explicação mostra essa data. Usar o de outubro e dizer "falta
     * dado" seria errado; copiar a concentração de setembro para outubro seria inventar.
     */
    Disponibilidade<IndicadorFii> indicadorFiiRecenteCom(int idadeMaximaEmDias, Predicate<IndicadorFii> temODado,
                                                        String nomeDoDado) {
        Optional<IndicadorFii> encontrado = indicadoresFii.stream().filter(temODado).findFirst();
        if (encontrado.isEmpty()) {
            return new Indisponivel<>("Nenhum %s cadastrado.".formatted(nomeDoDado));
        }
        IndicadorFii indicador = encontrado.get();
        long idade = ChronoUnit.DAYS.between(indicador.getDataReferencia(), hoje);
        if (idade > idadeMaximaEmDias) {
            return new Indisponivel<>("O %s mais recente é de %s (%d dias atrás; máximo %d)."
                .formatted(nomeDoDado, indicador.getDataReferencia(), idade, idadeMaximaEmDias));
        }
        return new Disponivel<>(indicador);
    }

    /** A cotação mais recente, se tiver no máximo {@code idadeMaximaEmDias}. */
    Disponibilidade<CotacaoResumo> cotacaoRecente(int idadeMaximaEmDias) {
        if (ultimaCotacao.isEmpty()) {
            return new Indisponivel<>("Nenhuma cotação cadastrada.");
        }
        CotacaoResumo cotacao = ultimaCotacao.get();
        long idade = ChronoUnit.DAYS.between(cotacao.dataPregao(), hoje);
        if (idade > idadeMaximaEmDias) {
            return new Indisponivel<>("A cotação mais recente é de %s (%d dias atrás; máximo %d)."
                .formatted(cotacao.dataPregao(), idade, idadeMaximaEmDias));
        }
        return new Disponivel<>(cotacao);
    }
}
