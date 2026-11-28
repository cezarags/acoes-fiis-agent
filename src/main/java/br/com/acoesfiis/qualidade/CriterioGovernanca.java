package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Governança medida pelo segmento de listagem da B3. É uma aproximação objetiva: não
 * captura tudo (um histórico de escândalos, por exemplo), mas garante um piso de
 * proteção ao minoritário que está escrito em contrato com a bolsa.
 */
@Component
@Order(70)
class CriterioGovernanca implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioGovernanca(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "GOVERNANCA";
    }

    @Override
    public String descricao() {
        return "Segmento de listagem da B3 com regras mínimas de governança";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.ACAO;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        Optional<SegmentoDeListagem> segmento = dados.perfil().flatMap(PerfilDeAnalise::getSegmentoDeListagem);
        if (segmento.isEmpty()) {
            return insuficiente(DadosDoAtivo.SEM_PERFIL);
        }
        Set<SegmentoDeListagem> aceitos = regras.acoes().segmentosAceitos();
        String detalhe = "Segmento %s (aceitos: %s).".formatted(segmento.get(), aceitos);
        return aceitos.contains(segmento.get()) ? aprovado(detalhe) : reprovado(detalhe);
    }
}
