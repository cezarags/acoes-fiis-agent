package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.ControleEstatal;
import br.com.acoesfiis.ativo.TipoAtivo;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Interferência do governo. Por padrão é um <b>alerta</b>, não uma reprovação: há
 * estatais lucrativas e boas pagadoras, e a decisão de aceitar o risco é do investidor.
 * Mas o alerta sempre aparece, e quem quiser pode transformar controle estatal em
 * reprovação com {@code qualidade.bloquear-controle-estatal=true}.
 *
 * <p>O texto do alerta vem do próprio {@link ControleEstatal}, para que a mensagem seja
 * a mesma em todo o sistema (cadastro, carteira e filtro).
 */
@Component
@Order(80)
class CriterioInterferenciaEstatal implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioInterferenciaEstatal(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "INTERFERENCIA_ESTATAL";
    }

    @Override
    public String descricao() {
        return "Risco de interferência do governo na gestão";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return true;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        ControleEstatal controle = dados.ativo().controleEstatal();
        return switch (controle) {
            case PRIVADO -> aprovado("Sem participação relevante do governo.");
            case INFLUENCIA_ESTATAL -> alerta(controle.alerta().orElseThrow());
            case CONTROLE_ESTATAL -> regras.bloquearControleEstatal()
                ? reprovado(controle.alerta().orElseThrow() + " A política configurada reprova ativos estatais.")
                : alerta(controle.alerta().orElseThrow());
        };
    }
}
