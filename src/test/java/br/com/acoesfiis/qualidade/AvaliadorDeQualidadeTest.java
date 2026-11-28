package br.com.acoesfiis.qualidade;

import static br.com.acoesfiis.qualidade.Cenarios.acao;
import static br.com.acoesfiis.qualidade.Cenarios.acaoSaudavel;
import static br.com.acoesfiis.qualidade.Cenarios.demonstrativos;
import static br.com.acoesfiis.qualidade.Cenarios.dividendosAnuais;
import static br.com.acoesfiis.qualidade.Cenarios.fiiSaudavel;
import static br.com.acoesfiis.qualidade.Cenarios.perfilDeEmpresa;
import static br.com.acoesfiis.qualidade.Cenarios.regrasPadrao;
import static br.com.acoesfiis.qualidade.Cenarios.todosOsCriterios;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.acoesfiis.ativo.ControleEstatal;
import br.com.acoesfiis.ativo.TipoAtivo;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** O filtro como um todo: combinação dos critérios, fail-closed e o "passaporte". */
class AvaliadorDeQualidadeTest {

    private final AvaliadorDeQualidade avaliador = new AvaliadorDeQualidade(todosOsCriterios(regrasPadrao()));

    @Test
    void acaoSaudavelEhAprovadaComTodosOsCriteriosDeAcao() {
        ResultadoDaAvaliacao resultado = avaliador.avaliar(acaoSaudavel());

        assertThat(resultado.aprovado()).isTrue();
        assertThat(resultado.bloqueios()).isEmpty();
        assertThat(resultado.criterios()).extracting(ResultadoDoCriterio::codigo).containsExactly(
            "LUCRO_CONSISTENTE", "ROE_CONSISTENTE", "MARGEM_ESTAVEL", "ENDIVIDAMENTO", "INDICE_DE_BASILEIA",
            "DIVIDENDOS_CONSTANTES", "GOVERNANCA", "INTERFERENCIA_ESTATAL");
    }

    @Test
    void fiiSaudavelEhAprovadoSoComCriteriosDeFii() {
        ResultadoDaAvaliacao resultado = avaliador.avaliar(fiiSaudavel());

        assertThat(resultado.aprovado()).isTrue();
        assertThat(resultado.criterios()).extracting(ResultadoDoCriterio::codigo).containsExactly(
            "INTERFERENCIA_ESTATAL", "RENDIMENTOS_RECORRENTES", "VACANCIA", "CONCENTRACAO",
            "PRECO_SOBRE_VALOR_PATRIMONIAL");
    }

    @Test
    void umUnicoCriterioReprovadoReprovaOAtivo() {
        var semDividendoEm2024 = dividendosAnuais(2020, 2025).stream()
            .filter(p -> p.dataCom().getYear() != 2024).toList();

        ResultadoDaAvaliacao resultado = avaliador.avaliar(
            acao(Optional.of(perfilDeEmpresa()), demonstrativos(2020, 2025), semDividendoEm2024));

        assertThat(resultado.aprovado()).isFalse();
        assertThat(resultado.bloqueios()).singleElement().asString().startsWith("DIVIDENDOS_CONSTANTES");
    }

    @Test
    void ativoSemNenhumDadoEhReprovadoENuncaAprovadoPorOmissao() {
        ResultadoDaAvaliacao resultado = avaliador.avaliar(acao(Optional.empty(), List.of(), List.of()));

        assertThat(resultado.aprovado()).isFalse();
        assertThat(resultado.criterios())
            .filteredOn(c -> !c.codigo().equals("INTERFERENCIA_ESTATAL"))
            .allMatch(c -> c.situacao() == Situacao.DADOS_INSUFICIENTES);
    }

    @Test
    void estatalSaudavelEhAprovadaMasCarregaOAlerta() {
        var dados = acao(ControleEstatal.CONTROLE_ESTATAL, Optional.of(perfilDeEmpresa()),
            demonstrativos(2020, 2025), dividendosAnuais(2020, 2025));

        ResultadoDaAvaliacao resultado = avaliador.avaliar(dados);

        assertThat(resultado.aprovado()).isTrue();
        assertThat(resultado.alertas()).containsExactly(ControleEstatal.CONTROLE_ESTATAL.alerta().orElseThrow());
    }

    @Test
    void criterioQueLancaExcecaoReprovaEmVezDeAprovar() {
        List<CriterioDeQualidade> criterios = new ArrayList<>(todosOsCriterios(regrasPadrao()));
        criterios.add(new CriterioQueQuebra());

        ResultadoDaAvaliacao resultado = new AvaliadorDeQualidade(criterios).avaliar(acaoSaudavel());

        assertThat(resultado.aprovado()).isFalse();
        assertThat(resultado.bloqueios()).singleElement().asString().contains("QUEBRA", "Erro inesperado");
    }

    @Test
    void semCriteriosNaoHaAprovacao() {
        assertThat(new AvaliadorDeQualidade(List.of()).avaliar(acaoSaudavel()).aprovado()).isFalse();
    }

    @Test
    void passaporteSoPodeSerEmitidoParaAtivoAprovado() {
        ResultadoDaAvaliacao reprovado = avaliador.avaliar(acao(Optional.empty(), List.of(), List.of()));
        ResultadoDaAvaliacao aprovado = avaliador.avaliar(acaoSaudavel());

        assertThatThrownBy(() -> new AtivoAprovado(reprovado)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new AtivoAprovado(aprovado).ticker()).isEqualTo("WEGE3");
    }

    /** Critério com bug, para provar que exceção não vira aprovação. */
    private static final class CriterioQueQuebra implements CriterioDeQualidade {

        @Override
        public String codigo() {
            return "QUEBRA";
        }

        @Override
        public String descricao() {
            return "Sempre lança exceção";
        }

        @Override
        public boolean aplicaA(TipoAtivo tipo) {
            return true;
        }

        @Override
        public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
            throw new IllegalStateException("bug simulado");
        }
    }
}
